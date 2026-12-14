package com.nep.yozora.file.asset.service;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.dto.PresignUploadRequest;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.model.vo.PresignUploadVO;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.storage.model.PresignedUploadResult;
import com.nep.yozora.file.common.storage.model.StoredObjectMeta;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件上传服务
 * 负责签发私有桶暂存区直传凭证，并在上传完成后执行魔数校验与原子拷贝转正
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileUploadService {
    private final FileObjectMapper fileObjectMapper;
    private final ObjectStorageService objectStorageService;
    private final FileContentInspector fileContentInspector;
    private final FileProperties fileProperties;
    private final IdentifierGenerator identifierGenerator;

    /**
     * 申请文件直传预签名上传凭证并创建上传记录
     *
     * @param request     预签名上传请求参数
     * @param authAccount 当前认证账号信息
     * @return 预签名上传结果视图
     */
    public PresignUploadVO presignUpload(PresignUploadRequest request, AuthAccount authAccount) {
        // 解析默认可见性并校验账号权限
        FileVisibility visibility = request.visibility() == null ? FileVisibility.PUBLIC : request.visibility();
        if (authAccount.isUserAccount() && visibility != FileVisibility.PUBLIC) {
            log.warn("普通用户尝试申请非公开文件上传凭证被拒绝: uploaderId={}, visibility={}",
                    authAccount.accountId(), visibility);
            throw new BusinessException(ApiCode.FORBIDDEN, "普通用户仅允许上传公开文件");
        }

        // 校验声明的 MIME 类型、原始文件名扩展名与文件大小限制
        FileType fileType = FileType.requireByMimeType(request.contentType());
        String originalName = sanitizeOriginalName(request.originalName());
        if (!fileType.matchesFilename(originalName)) {
            throw new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED, "文件扩展名与声明的文件类型不匹配");
        }

        long maxSizeBytes = fileProperties.upload().maxSizeBytes(authAccount.accountType());
        if (request.fileSize() > maxSizeBytes) {
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        // 生成正式落位路径并向私有桶暂存区签发 S3 预签名上传链接
        OffsetDateTime now = TimeUtils.utcNow();
        String bucket = fileProperties.storage().resolveBucket(visibility);
        FileObject fileObject = new FileObject();
        long fileId = identifierGenerator.nextId(fileObject).longValue();
        String objectKey = ObjectKeyUtils.generateObjectKey(fileType, fileId, now);
        String stagingBucket = fileProperties.storage().privateBucket();
        String stagingKey = ObjectKeyUtils.toStagingKey(objectKey);
        PresignedUploadResult presignedUploadResult = objectStorageService.presignPutObject(
                stagingBucket,
                stagingKey,
                fileType.getMimeType(),
                request.fileSize());

        // 持久化初始上传中的文件记录
        fileObject.setId(fileId);
        fileObject.setCategory(fileType.getCategory());
        fileObject.setVisibility(visibility);
        fileObject.setBucket(bucket);
        fileObject.setObjectKey(objectKey);
        fileObject.setOriginalName(originalName);
        fileObject.setContentType(fileType.getMimeType());
        fileObject.setFileSize(request.fileSize());
        fileObject.setStatus(FileStatus.UPLOADING);
        fileObject.setUploaderId(authAccount.accountId());
        fileObject.setUploaderType(authAccount.accountType());
        fileObject.setExpiresAt(presignedUploadResult.expiresAt());
        fileObjectMapper.insert(fileObject);

        log.info(
                "已签发文件预签名上传凭证: fileId={}, uploaderId={}, uploaderType={}, visibility={}, contentType={}, fileSize={}, objectKey={}",
                fileId, authAccount.accountId(), authAccount.accountType(), visibility,
                fileType.getMimeType(), request.fileSize(), objectKey);

        return PresignUploadVO.of(fileId, presignedUploadResult);
    }

    /**
     * 确认文件上传完成并校验存储对象真实性与合法性
     *
     * @param fileId      文件 ID
     * @param authAccount 当前认证账号信息
     * @return 可用状态的文件对象视图
     */
    public FileObjectVO completeUpload(Long fileId, AuthAccount authAccount) {
        // 查询文件记录并校验上传者归属权限
        FileObject fileObject = fileObjectMapper.selectById(fileId);
        if (fileObject == null) {
            throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
        }
        if (!authAccount.accountId().equals(fileObject.getUploaderId())
                || authAccount.accountType() != fileObject.getUploaderType()) {
            log.warn("无权限确认他人文件上传: fileId={}, operatorId={}, operatorType={}, ownerId={}, ownerType={}",
                    fileId, authAccount.accountId(), authAccount.accountType(),
                    fileObject.getUploaderId(), fileObject.getUploaderType());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权限操作该文件");
        }

        // 已处于可用状态时直接返回，保证接口幂等
        if (FileStatus.AVAILABLE == fileObject.getStatus()) {
            log.debug("文件已完成确认，幂等返回: fileId={}", fileId);
            return FileObjectVO.of(fileObject,
                    resolveAccessUrl(fileObject, authAccount.isAdminAccount()));
        }
        if (FileStatus.UPLOADING != fileObject.getStatus()) {
            log.warn("当前文件状态不允许确认上传: fileId={}, status={}", fileId, fileObject.getStatus());
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }
        if (fileObject.getExpiresAt() != null && fileObject.getExpiresAt().isBefore(TimeUtils.utcNow())) {
            log.warn("文件上传凭证已过期，中止上传: fileId={}, expiresAt={}", fileId, fileObject.getExpiresAt());
            abortUploadingFile(fileObject, FileStatus.EXPIRED);
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        String stagingBucket = fileProperties.storage().privateBucket();
        String stagingKey = ObjectKeyUtils.toStagingKey(fileObject.getObjectKey());

        // 查询暂存对象元信息并校验实际文件体积
        StoredObjectMeta meta = objectStorageService.headObject(stagingBucket, stagingKey)
                .orElseThrow(() -> {
                    log.warn("确认上传时暂存对象不存在: fileId={}, stagingBucket={}, stagingKey={}",
                            fileId, stagingBucket, stagingKey);
                    return new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED);
                });
        if (meta.contentLength() <= 0) {
            log.warn("暂存对象内容为空，中止上传: fileId={}, stagingBucket={}, stagingKey={}",
                    fileId, stagingBucket, stagingKey);
            abortUploadingFile(fileObject, FileStatus.FAILED);
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "上传文件内容为空");
        }
        long maxSizeBytes = fileProperties.upload().maxSizeBytes(authAccount.accountType());
        if (meta.contentLength() > maxSizeBytes) {
            log.warn("上传对象实际大小超限，中止上传: fileId={}, actualSize={}, maxSize={}",
                    fileId, meta.contentLength(), maxSizeBytes);
            abortUploadingFile(fileObject, FileStatus.FAILED);
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        // 按 ETag 条件嗅探暂存对象魔数，校验不通过时标记终态（暂存对象由私有桶生命周期规则自动清理）
        FileType expectedType = FileType.requireByMimeType(fileObject.getContentType());
        FileType verifiedType;
        try {
            verifiedType = fileContentInspector.inspectAndVerify(stagingBucket, stagingKey, expectedType, meta.eTag());
        } catch (BusinessException ex) {
            if (ex.getApiCode() == FileApiCode.FILE_CONTENT_INVALID
                    || ex.getApiCode() == FileApiCode.FILE_TYPE_NOT_SUPPORTED) {
                abortUploadingFile(fileObject, FileStatus.FAILED);
            }
            throw ex;
        }

        // 按源 ETag 条件原子拷贝转正至正式路径，并仅在最终落库前规范化一次 ETag
        String copiedEtag = objectStorageService.copyObject(
                stagingBucket,
                stagingKey,
                fileObject.getBucket(),
                fileObject.getObjectKey(),
                verifiedType.getMimeType(),
                meta.eTag());
        String rawEtag = StringUtils.hasText(copiedEtag) ? copiedEtag : meta.eTag();
        String normalizedEtag = rawEtag != null ? rawEtag.replace("\"", "") : null;

        // 基于上传中状态执行乐观更新，将文件流转为可用状态
        int updated = fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .eq(FileObject::getId, fileObject.getId())
                .eq(FileObject::getStatus, FileStatus.UPLOADING)
                .set(FileObject::getStatus, FileStatus.AVAILABLE)
                .set(FileObject::getContentType, verifiedType.getMimeType())
                .set(FileObject::getFileSize, meta.contentLength())
                .set(FileObject::getEtag, normalizedEtag)
                .set(FileObject::getUpdatedAt, TimeUtils.utcNow()));

        // 并发确认冲突时回查最新记录状态
        if (updated == 0) {
            FileObject latest = fileObjectMapper.selectById(fileId);
            if (latest != null && latest.getStatus() == FileStatus.AVAILABLE) {
                log.debug("并发确认已完成，回查幂等返回: fileId={}", fileId);
                return FileObjectVO.of(latest,
                        resolveAccessUrl(latest, authAccount.isAdminAccount()));
            }
            // 并发失效（如已被定时任务标为过期）时回滚刚拷入正式路径的孤儿对象
            deleteObjectQuietly(fileObject.getBucket(), fileObject.getObjectKey());
            log.warn("确认上传发生并发状态冲突: fileId={}, latestStatus={}",
                    fileId, latest != null ? latest.getStatus() : null);
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        fileObject.setStatus(FileStatus.AVAILABLE);
        fileObject.setContentType(verifiedType.getMimeType());
        fileObject.setFileSize(meta.contentLength());
        fileObject.setEtag(normalizedEtag);

        log.info("文件上传确认并转正完成: fileId={}, uploaderId={}, contentType={}, fileSize={}, objectKey={}",
                fileId, authAccount.accountId(), verifiedType.getMimeType(),
                meta.contentLength(), fileObject.getObjectKey());

        return FileObjectVO.of(fileObject,
                resolveAccessUrl(fileObject, authAccount.isAdminAccount()));
    }

    /**
     * 中止上传中的文件并标记为目标终态（暂存区对象由私有桶 S3 生命周期规则自动过期清理）
     *
     * @param fileObject   文件实体对象
     * @param targetStatus 目标终态
     */
    private void abortUploadingFile(FileObject fileObject, FileStatus targetStatus) {
        OffsetDateTime now = TimeUtils.utcNow();

        int updated = fileObjectMapper.update(null, new LambdaUpdateWrapper<FileObject>()
                .eq(FileObject::getId, fileObject.getId())
                .eq(FileObject::getStatus, FileStatus.UPLOADING)
                .set(FileObject::getStatus, targetStatus)
                .set(FileObject::getUpdatedAt, now));
        if (updated > 0) {
            log.warn("上传记录已标记为异常终态，暂存对象将由生命周期规则自动清理: fileId={}, targetStatus={}, objectKey={}",
                    fileObject.getId(), targetStatus, fileObject.getObjectKey());
        }
    }

    /**
     * 静默删除指定对象，用于并发冲突时回滚刚转正的正式路径对象
     *
     * @param bucket    存储桶名称
     * @param objectKey 对象键
     */
    private void deleteObjectQuietly(String bucket, String objectKey) {
        try {
            objectStorageService.deleteObject(bucket, objectKey);
        } catch (RuntimeException ex) {
            log.warn("并发冲突回滚正式对象失败: bucket={}, objectKey={}", bucket, objectKey, ex);
        }
    }

    /**
     * 清洗原始文件名，移除换行符与目录路径前缀
     *
     * @param originalName 原始文件名
     * @return 清洗后的纯文件名
     */
    private String sanitizeOriginalName(String originalName) {
        // 替换换行符并截取最后一个路径分隔符后的文件名
        String cleaned = originalName.strip().replace('\r', ' ').replace('\n', ' ');
        int slashIndex = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
        if (slashIndex >= 0) {
            cleaned = cleaned.substring(slashIndex + 1).strip();
        }
        if (!StringUtils.hasText(cleaned)) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "原始文件名不能为空");
        }
        return cleaned;
    }

    private String resolveAccessUrl(FileObject fileObject, boolean includePrivateUrl) {
        return objectStorageService.resolveAccessUrl(
                fileObject.getStatus(),
                fileObject.getVisibility(),
                fileObject.getBucket(),
                fileObject.getObjectKey(),
                includePrivateUrl);
    }
}