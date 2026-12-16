package com.nep.yozora.file.common.storage;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.constants.StorageConstants;
import com.nep.yozora.file.common.storage.model.CompletedPartInput;
import com.nep.yozora.file.common.storage.model.PresignedPartResult;
import com.nep.yozora.file.common.storage.model.UploadedPartMeta;
import com.nep.yozora.file.common.utils.S3ExceptionUtils;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.ListPartsRequest;
import software.amazon.awssdk.services.s3.model.ListPartsResponse;
import software.amazon.awssdk.services.s3.model.Part;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedUploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

@Slf4j
@Component
@RequiredArgsConstructor
public class MultipartStorageService {
    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final FileProperties fileProperties;

    /**
     * 初始化对象存储的分片上传会话
     *
     * @param bucket      存储桶名称
     * @param objectKey   对象键名
     * @param contentType 文件内容类型
     * @return S3 分片上传会话标识
     */
    public String createMultipartUpload(String bucket, String objectKey, String contentType) {
        // 构建初始化分片上传请求
        CreateMultipartUploadRequest createMultipartUploadRequest = CreateMultipartUploadRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType(contentType)
                .build();

        try {
            // 调用 S3 客户端创建分片上传任务并提取会话标识
            CreateMultipartUploadResponse response = s3Client.createMultipartUpload(createMultipartUploadRequest);
            String uploadId = response.uploadId();

            // 校验返回的上传标识是否有效
            if (!StringUtils.hasText(uploadId)) {
                log.error("初始化分片上传会话返回空 uploadId: bucket={}, objectKey={}", bucket, objectKey);
                throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "初始化分片上传会话失败");
            }
            return uploadId;
        } catch (SdkException ex) {
            log.error("初始化分片上传会话失败: bucket={}, objectKey={}", bucket, objectKey, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "初始化分片上传会话失败");
        }
    }

    /**
     * 为指定分片生成预签名上传链接
     *
     * @param bucket     存储桶名称
     * @param objectKey  对象键名
     * @param uploadId   分片上传会话标识
     * @param partNumber 分片编号
     * @return 包含预签名链接和过期时间的分片结果
     */
    public PresignedPartResult presignUploadPart(
            String bucket,
            String objectKey,
            String uploadId,
            int partNumber) {
        // 计算分片上传链接的有效期及过期时间点
        Duration expire = fileProperties.multipart().partUrlExpire();
        OffsetDateTime expiresAt = TimeUtils.utcNow().plus(expire);

        // 构建分片上传基础请求（不签 Content-Length 以避免浏览器及代理签名冲突）
        UploadPartRequest uploadPartRequest = UploadPartRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .partNumber(partNumber)
                .build();

        try {
            // 生成带有效期的分片预签名请求并封装返回结果
            PresignedUploadPartRequest presignedUploadPartRequest = s3Presigner
                    .presignUploadPart(UploadPartPresignRequest.builder()
                            .signatureDuration(expire)
                            .uploadPartRequest(uploadPartRequest)
                            .build());

            return new PresignedPartResult(partNumber, presignedUploadPartRequest.url().toString(), expiresAt);
        } catch (SdkException ex) {
            log.error("生成分片预签名上传链接失败: bucket={}, objectKey={}, uploadId={}, partNumber={}",
                    bucket, objectKey, uploadId, partNumber, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "生成分片上传链接失败");
        }
    }

    /**
     * 查询指定分片上传会话已上传的所有分片元数据列表
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键名
     * @param uploadId  分片上传会话标识
     * @return 已上传分片元数据列表；若 S3 侧该分片会话已不存在则返回空
     */
    public Optional<List<UploadedPartMeta>> listParts(String bucket, String objectKey, String uploadId) {
        List<UploadedPartMeta> metaList = new ArrayList<>();
        Integer partNumberMarker = null;

        ListPartsResponse response;
        try {
            // 循环分页拉取全部分片记录直到不再截断
            do {
                // 构建分片列表查询请求并设置分页游标
                ListPartsRequest.Builder builder = ListPartsRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .uploadId(uploadId)
                        .maxParts(StorageConstants.S3_LIST_PAGE_SIZE);
                if (partNumberMarker != null) {
                    builder.partNumberMarker(partNumberMarker);
                }

                // 执行查询并转换已上传分片的元数据
                response = s3Client.listParts(builder.build());
                if (response.hasParts()) {
                    for (Part part : response.parts()) {
                        metaList.add(
                                new UploadedPartMeta(
                                        part.partNumber(), part.eTag(), part.size() != null ? part.size() : 0L));
                    }
                }

                // 更新下一页分片编号游标
                partNumberMarker = response.nextPartNumberMarker();
            } while (Boolean.TRUE.equals(response.isTruncated()));

            return Optional.of(List.copyOf(metaList));
        } catch (S3Exception ex) {
            if (S3ExceptionUtils.isNoSuchUpload(ex)) {
                log.warn("查询已上传分片时 S3 会话不存在: bucket={}, objectKey={}, uploadId={}, status={}",
                        bucket, objectKey, uploadId, ex.statusCode());
                return Optional.empty();
            }
            log.error("查询已上传分片列表失败: bucket={}, objectKey={}, uploadId={}, status={}",
                    bucket, objectKey, uploadId, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "查询已上传分片列表失败");
        } catch (SdkException ex) {
            log.error("查询已上传分片列表失败: bucket={}, objectKey={}, uploadId={}",
                    bucket, objectKey, uploadId, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "查询已上传分片列表失败");
        }
    }

    /**
     * 合并所有已上传分片以完成对象上传
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键名
     * @param uploadId  分片上传会话标识
     * @param parts     按分片编号升序排列的已完成分片列表
     * @return 合并成功时返回对象 ETag（空 ETag 以空字符串兜底）；若 S3 侧会话已不存在则返回空
     */
    public Optional<String> completeMultipartUpload(
            String bucket,
            String objectKey,
            String uploadId,
            List<CompletedPartInput> parts) {
        // 将分片输入参数转换为 S3 SDK 所需的已完成分片对象列表
        List<CompletedPart> completedParts = parts.stream()
                .map(part -> CompletedPart.builder()
                        .partNumber(part.partNumber())
                        .eTag(part.eTag())
                        .build())
                .toList();

        // 构建合并分片请求
        CompleteMultipartUploadRequest completeMultipartUploadRequest = CompleteMultipartUploadRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .multipartUpload(CompletedMultipartUpload.builder()
                        .parts(completedParts)
                        .build())
                .build();

        try {
            // 执行合并请求并返回合并后对象的 ETag（成功分支确保非 Optional.empty）
            CompleteMultipartUploadResponse response = s3Client.completeMultipartUpload(completeMultipartUploadRequest);
            return Optional.of(response.eTag() != null ? response.eTag() : "");
        } catch (S3Exception ex) {
            if (S3ExceptionUtils.isNoSuchUpload(ex)) {
                log.warn("合并分片时 S3 会话不存在: bucket={}, objectKey={}, uploadId={}, status={}",
                        bucket, objectKey, uploadId, ex.statusCode());
                return Optional.empty();
            }
            if (S3ExceptionUtils.isPartIncomplete(ex)) {
                log.warn("合并分片校验不通过: bucket={}, objectKey={}, uploadId={}, code={}, status={}",
                        bucket, objectKey, uploadId, S3ExceptionUtils.extractErrorCode(ex), ex.statusCode());
                throw new BusinessException(FileApiCode.FILE_PART_INCOMPLETE);
            }
            log.error("合并分片对象失败: bucket={}, objectKey={}, uploadId={}, status={}",
                    bucket, objectKey, uploadId, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "合并分片对象失败");
        } catch (SdkException ex) {
            log.error("合并分片对象失败: bucket={}, objectKey={}, uploadId={}",
                    bucket, objectKey, uploadId, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "合并分片对象失败");
        }
    }

    /**
     * 中止指定分片上传会话并回收对象存储未合并分片（会话不存在时幂等忽略）
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键名
     * @param uploadId  分片上传会话标识
     */
    public void abortMultipartUpload(String bucket, String objectKey, String uploadId) {
        AbortMultipartUploadRequest abortMultipartUploadRequest = AbortMultipartUploadRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .uploadId(uploadId)
                .build();

        try {
            s3Client.abortMultipartUpload(abortMultipartUploadRequest);
        } catch (S3Exception ex) {
            if (S3ExceptionUtils.isNoSuchUpload(ex)) {
                log.debug("S3 分片会话已不存在，忽略重复中止: bucket={}, objectKey={}, uploadId={}",
                        bucket, objectKey, uploadId);
                return;
            }
            log.error("中止分片上传失败: bucket={}, objectKey={}, uploadId={}, status={}",
                    bucket, objectKey, uploadId, ex.statusCode(), ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "中止分片上传失败");
        } catch (SdkException ex) {
            log.error("中止分片上传失败: bucket={}, objectKey={}, uploadId={}",
                    bucket, objectKey, uploadId, ex);
            throw new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "中止分片上传失败");
        }
    }
}
