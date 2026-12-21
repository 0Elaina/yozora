package com.nep.yozora.file.common.storage;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.common.constants.StorageConstants;
import com.nep.yozora.file.common.storage.model.PresignedUploadResult;
import com.nep.yozora.file.common.storage.model.StoredObjectMeta;
import com.nep.yozora.file.common.utils.S3ExceptionUtils;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CopyObjectRequest;
import software.amazon.awssdk.services.s3.model.CopyObjectResponse;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.DeletedObject;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.MetadataDirective;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Error;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

/**
 * 对象存储服务
 * 封装 S3 对象的预签名、元信息查询、条件读取、原子拷贝转正、删除与访问地址解析
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ObjectStorageService {
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final FileProperties fileProperties;

    /**
     * 生成对象预签名上传链接
     *
     * @param bucket        存储桶名称
     * @param objectKey     对象键
     * @param contentType   文件 MIME 类型
     * @param contentLength 文件字节长度
     * @return 预签名上传结果，包含上传地址、必需请求头与过期时间
     */
    public PresignedUploadResult presignPutObject(
            String bucket,
            String objectKey,
            String contentType,
            long contentLength) {
        Duration expire = fileProperties.storage().uploadUrlExpire();
        OffsetDateTime expiresAt = TimeUtils.utcNow().plus(expire);

        try {
            PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(contentType)
                    .contentLength(contentLength)
                    .build();
            PresignedPutObjectRequest presignedPutObjectRequest = s3Presigner
                    .presignPutObject(PutObjectPresignRequest.builder()
                            .signatureDuration(expire)
                            .putObjectRequest(putObjectRequest)
                            .build());

            return new PresignedUploadResult(
                    presignedPutObjectRequest.url().toString(),
                    Map.of(HttpHeaders.CONTENT_TYPE, contentType),
                    expiresAt);
        } catch (SdkException ex) {
            log.error("生成文件预签名上传链接失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "生成文件上传凭证失败");
        }
    }

    /**
     * 生成对象预签名下载链接
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键
     * @return 预签名下载 URL
     */
    public String presignGetObject(String bucket, String objectKey) {
        Duration expire = fileProperties.storage().downloadUrlExpire();
        try {
            GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build();

            PresignedGetObjectRequest presignedGetObjectRequest = s3Presigner
                    .presignGetObject(GetObjectPresignRequest.builder()
                            .signatureDuration(expire)
                            .getObjectRequest(getObjectRequest)
                            .build());

            return presignedGetObjectRequest.url().toString();
        } catch (SdkException ex) {
            log.error("生成文件预签名下载链接失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "生成文件访问链接失败");
        }
    }

    /**
     * 查询存储对象元信息
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键
     * @return 对象元信息，对象不存在时返回空
     */
    public Optional<StoredObjectMeta> headObject(String bucket, String objectKey) {
        try {
            HeadObjectResponse response = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build());
            long contentLength = response.contentLength() != null ? response.contentLength() : 0L;
            // 保留原始 ETag，供后续 If-Match / CopySourceIfMatch 直接透传
            return Optional.of(new StoredObjectMeta(contentLength, response.contentType(), response.eTag()));
        } catch (NoSuchKeyException ex) {
            return Optional.empty();
        } catch (S3Exception ex) {
            // 兼容返回 404 状态码的 S3 实现
            if (S3ExceptionUtils.isNotFound(ex)) {
                return Optional.empty();
            }
            log.error("查询存储对象元信息失败: bucket={}, objectKey={}, status={}",
                    bucket, objectKey, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "查询存储对象元信息失败");
        } catch (SdkException ex) {
            log.error("查询存储对象元信息失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "查询存储对象元信息失败");
        }
    }

    /**
     * 按条件读取存储对象开头的指定字节内容
     *
     * @param bucket       存储桶名称
     * @param objectKey    对象键
     * @param maxBytes     最大读取字节数
     * @param expectedEtag 预期对象 ETag（非空时通过 If-Match 防止读取期间并发篡改）
     * @return 读取到的字节数组，空文件或无效长度时返回空数组
     */
    public byte[] readObjectPrefix(String bucket, String objectKey, int maxBytes, String expectedEtag) {
        if (maxBytes <= 0) {
            return new byte[0];
        }
        try {
            // 通过 Range 头仅拉取文件前缀字节
            GetObjectRequest.Builder builder = GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .range("bytes=0-" + (maxBytes - 1));

            if (StringUtils.hasText(expectedEtag)) {
                builder.ifMatch(expectedEtag);
            }
            GetObjectRequest getObjectRequest = builder.build();

            return s3Client.getObjectAsBytes(getObjectRequest).asByteArray();
        } catch (NoSuchKeyException ex) {
            throw new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED, "存储对象不存在或尚未上传完成");
        } catch (S3Exception ex) {
            if (S3ExceptionUtils.isNotFound(ex)) {
                throw new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED, "存储对象不存在或尚未上传完成");
            }
            // 空文件请求字节范围会返回 416，视为读取到空内容
            if (S3ExceptionUtils.isRangeNotSatisfiable(ex)) {
                return new byte[0];
            }
            // If-Match 校验失败说明对象在校验期间被并发覆盖
            if (S3ExceptionUtils.isPreconditionFailed(ex)) {
                log.warn("存储对象在读取校验期间发生变更: bucket={}, objectKey={}, expectedEtag={}",
                        bucket, objectKey, expectedEtag);
                throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "上传文件在校验期间发生变更，请重试");
            }
            log.error("读取存储对象内容失败: bucket={}, objectKey={}, status={}",
                    bucket, objectKey, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "读取存储对象内容失败");
        } catch (SdkException ex) {
            log.error("读取存储对象内容失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "读取存储对象内容失败");
        }
    }

    /**
     * 直接上传内存字节数组至指定存储桶并返回清理双引号后的 ETag
     *
     * @param bucket      存储桶名称
     * @param objectKey   对象键
     * @param contentType MIME 类型
     * @param content     文件字节内容
     * @return 规范化后的 ETag
     */
    public String putObject(String bucket, String objectKey, String contentType, byte[] content) {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .contentType(contentType)
                    .contentLength((long) content.length)
                    .build();
            String rawEtag = s3Client.putObject(request, RequestBody.fromBytes(content)).eTag();
            return rawEtag != null ? rawEtag.replace("\"", "") : null;
        } catch (SdkException ex) {
            log.error("上传对象至存储桶失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "写入存储对象失败");
        }
    }

    /**
     * 按源对象 ETag 条件原子拷贝转正至目标路径
     *
     * @param sourceBucket       源存储桶名称
     * @param sourceKey          源对象键
     * @param targetBucket       目标存储桶名称
     * @param targetKey          目标对象键
     * @param contentType        目标对象规范化 MIME 类型
     * @param expectedSourceEtag 预期源对象 ETag（非空时通过 CopySourceIfMatch 防 TOCTOU）
     * @return 目标对象原始 ETag
     */
    public String copyObject(
            String sourceBucket,
            String sourceKey,
            String targetBucket,
            String targetKey,
            String contentType,
            String expectedSourceEtag) {
        CopyObjectRequest.Builder builder = CopyObjectRequest.builder()
                .sourceBucket(sourceBucket)
                .sourceKey(sourceKey)
                .destinationBucket(targetBucket)
                .destinationKey(targetKey)
                .metadataDirective(MetadataDirective.REPLACE)
                .contentType(contentType);

        if (StringUtils.hasText(expectedSourceEtag)) {
            builder.copySourceIfMatch(expectedSourceEtag);
        }

        try {
            CopyObjectResponse response = s3Client.copyObject(builder.build());
            return response.copyObjectResult() != null ? response.copyObjectResult().eTag() : null;
        } catch (NoSuchKeyException ex) {
            throw new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED);
        } catch (S3Exception ex) {
            if (S3ExceptionUtils.isNotFound(ex)) {
                throw new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED);
            }
            if (S3ExceptionUtils.isPreconditionFailed(ex)) {
                log.warn("暂存对象在转正拷贝期间发生变更: sourceBucket={}, sourceKey={}, expectedEtag={}",
                        sourceBucket, sourceKey, expectedSourceEtag);
                throw new BusinessException(FileApiCode.FILE_INVALID_STATUS, "上传文件在确认期间发生变更，请重试");
            }
            log.error("转正拷贝存储对象失败: sourceBucket={}, sourceKey={}, targetBucket={}, targetKey={}, status={}",
                    sourceBucket, sourceKey, targetBucket, targetKey, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "转正文件对象失败");
        } catch (SdkException ex) {
            log.error("转正拷贝存储对象失败: sourceBucket={}, sourceKey={}, targetBucket={}, targetKey={}",
                    sourceBucket, sourceKey, targetBucket, targetKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "转正文件对象失败");
        }
    }

    /**
     * 删除指定存储对象
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键
     */
    public void deleteObject(String bucket, String objectKey) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(objectKey)
                    .build());
        } catch (SdkException ex) {
            log.error("删除存储对象失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "删除存储对象失败");
        }
    }

    /**
     * 静默删除指定存储对象（异常仅记录告警日志，不向外抛出）
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键
     */
    public void deleteObjectQuietly(String bucket, String objectKey) {
        try {
            deleteObject(bucket, objectKey);
        } catch (RuntimeException ex) {
            log.warn("静默删除存储对象失败: bucket={}, objectKey={}", bucket, objectKey, ex);
        }
    }

    /**
     * 按对象键批量删除指定存储桶中的对象
     *
     * @param bucket     存储桶名称
     * @param objectKeys 待删除对象键集合
     * @return 成功删除的对象键集合
     */
    public Set<String> deleteObjects(String bucket, Collection<String> objectKeys) {
        if (objectKeys == null || objectKeys.isEmpty()) {
            return Set.of();
        }
        // 对待删除对象键去重
        List<String> keys = objectKeys.stream().distinct().toList();

        Set<String> deletedKeys = new HashSet<>();
        // 按单次批量上限分片执行删除
        for (int start = 0; start < keys.size(); start += StorageConstants.S3_MAX_BATCH_DELETE_KEYS) {
            int end = Math.min(start + StorageConstants.S3_MAX_BATCH_DELETE_KEYS, keys.size());
            List<ObjectIdentifier> identifiers = keys.subList(start, end).stream()
                    .map(key -> ObjectIdentifier.builder().key(key).build())
                    .toList();

            // 关闭静默模式以获取实际删除成功的对象键列表
            Delete delete = Delete.builder()
                    .objects(identifiers)
                    .quiet(false)
                    .build();

            DeleteObjectsRequest request = DeleteObjectsRequest.builder()
                    .bucket(bucket)
                    .delete(delete)
                    .build();

            try {
                DeleteObjectsResponse response = s3Client.deleteObjects(request);
                // 收集本批次删除成功的对象键
                if (response.hasDeleted()) {
                    for (DeletedObject deleted : response.deleted()) {
                        if (deleted.key() != null) {
                            deletedKeys.add(deleted.key());
                        }
                    }
                }
                // 记录部分对象删除失败的明细告警
                if (response.hasErrors()) {
                    for (S3Error error : response.errors()) {
                        log.warn("批量删除存储对象部分失败: bucket={}, objectKey={}, code={}, message={}",
                                bucket, error.key(), error.code(), error.message());
                    }
                }
            } catch (SdkException ex) {
                log.error("批量删除存储对象失败: bucket={}, count={}", bucket, identifiers.size(), ex);
                throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "批量删除存储对象失败");
            }
        }
        return Set.copyOf(deletedKeys);
    }

    /**
     * 根据文件可见性解析访问地址
     *
     * @param visibility        文件可见性
     * @param bucket            存储桶名称
     * @param objectKey         对象键
     * @param includePrivateUrl 私有文件是否生成临时预签名链接
     * @return 可访问的 URL，不满足返回条件时为 null
     */
    public String resolveAccessUrl(
            FileVisibility visibility,
            String bucket,
            String objectKey,
            boolean includePrivateUrl) {
        if (FileVisibility.PUBLIC == visibility) {
            return fileProperties.storage().buildPublicUrl(objectKey);
        } else if (FileVisibility.PRIVATE == visibility && includePrivateUrl) {
            return presignGetObject(bucket, objectKey);
        }
        return null;
    }

    /**
     * 根据文件状态与可见性解析访问地址（仅可用状态返回有效链接）
     *
     * @param status            文件状态
     * @param visibility        文件可见性
     * @param bucket            存储桶名称
     * @param objectKey         对象键
     * @param includePrivateUrl 私有文件是否生成临时预签名链接
     * @return 可访问的 URL，非可用状态或不满足条件时返回 null
     */
    public String resolveAccessUrl(
            FileStatus status,
            FileVisibility visibility,
            String bucket,
            String objectKey,
            boolean includePrivateUrl) {
        if (status != FileStatus.AVAILABLE) {
            return null;
        }
        return resolveAccessUrl(visibility, bucket, objectKey, includePrivateUrl);
    }

}