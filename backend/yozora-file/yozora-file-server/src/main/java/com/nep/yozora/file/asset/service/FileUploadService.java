package com.nep.yozora.file.asset.service;

import java.time.OffsetDateTime;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.dto.PendingUploadTicket;
import com.nep.yozora.file.asset.model.dto.PresignUploadRequest;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.model.vo.PresignUploadVO;
import com.nep.yozora.file.common.constants.FileRedisConstants;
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
 * 负责签发私有桶暂存区直传凭证（暂存 Redis TTL 自动过期），并在上传确认后执行魔数校验、原子拷贝转正与正式资产落库
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileUploadService {
    private final FileObjectMapper fileObjectMapper;
    private final ObjectStorageService objectStorageService;
    private final FileContentInspector fileContentInspector;
    private final RedisHelper redisHelper;
    private final FileProperties fileProperties;
    private final IdentifierGenerator identifierGenerator;

    /**
     * 申请文件直传预签名上传凭证并暂存短期上传票据至 Redis
     *
     * @param request     预签名上传请求参数
     * @param authAccount 当前认证账号信息
     * @return 预签名上传结果视图
     */
    public PresignUploadVO presignUpload(PresignUploadRequest request, AuthAccount authAccount) {
        FileVisibility visibility = request.visibility() == null ? FileVisibility.PUBLIC : request.visibility();
        if (authAccount.isUserAccount() && visibility != FileVisibility.PUBLIC) {
            log.warn("普通用户尝试申请非公开文件上传凭证被拒绝: uploaderId={}, visibility={}",
                    authAccount.accountId(), visibility);
            throw new BusinessException(ApiCode.FORBIDDEN, "普通用户仅允许上传公开文件");
        }

        FileType fileType = FileType.requireByMimeType(request.contentType());
        String originalName = ObjectKeyUtils.sanitizeOriginalName(request.originalName());
        if (!fileType.matchesFilename(originalName)) {
            throw new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED, "文件扩展名与声明的文件类型不匹配");
        }

        long maxSizeBytes = fileProperties.upload().maxSizeBytes(authAccount.accountType());
        if (request.fileSize() > maxSizeBytes) {
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        OffsetDateTime now = TimeUtils.utcNow();
        String bucket = fileProperties.storage().resolveBucket(visibility);
        long fileId = identifierGenerator.nextId(FileObject.class).longValue();
        String objectKey = ObjectKeyUtils.generateObjectKey(fileType, fileId, now);
        String stagingBucket = fileProperties.storage().privateBucket();
        String stagingKey = ObjectKeyUtils.toStagingKey(objectKey);

        PresignedUploadResult presignedUploadResult = objectStorageService.presignPutObject(
                stagingBucket,
                stagingKey,
                fileType.getMimeType(),
                request.fileSize());

        PendingUploadTicket ticket = new PendingUploadTicket(
                fileId,
                fileType.getCategory(),
                visibility,
                bucket,
                objectKey,
                originalName,
                fileType.getMimeType(),
                request.fileSize(),
                authAccount.accountId(),
                authAccount.accountType(),
                presignedUploadResult.expiresAt());

        redisHelper.setJson(
                FileRedisConstants.uploadTicketKey(fileId),
                ticket,
                fileProperties.storage().uploadUrlExpire());

        log.info(
                "已签发文件预签名上传凭证: fileId={}, uploaderId={}, uploaderType={}, visibility={}, contentType={}, fileSize={}, objectKey={}",
                fileId, authAccount.accountId(), authAccount.accountType(), visibility,
                fileType.getMimeType(), request.fileSize(), objectKey);

        return PresignUploadVO.of(fileId, presignedUploadResult);
    }

    /**
     * 确认文件上传完成、校验真实体积与魔数并转正落库正式资产记录（重复调用幂等）
     *
     * @param fileId      文件 ID
     * @param authAccount 当前认证账号信息
     * @return 可用状态的文件对象视图
     */
    public FileObjectVO completeUpload(Long fileId, AuthAccount authAccount) {
        // 先检查是否已完成转正落库，满足幂等返回与归属权校验
        FileObject existing = fileObjectMapper.selectById(fileId);
        if (existing != null) {
            requireOwnership(fileId, existing.getUploaderId(), existing.getUploaderType(), authAccount);
            if (existing.getStatus() == FileStatus.AVAILABLE) {
                log.debug("文件已完成确认，幂等返回: fileId={}", fileId);
                return FileObjectVO.of(existing, resolveAccessUrl(existing, authAccount.isAdminAccount()));
            }
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        // 从 Redis 读取短期上传凭证并校验归属权与有效期
        String ticketKey = FileRedisConstants.uploadTicketKey(fileId);
        PendingUploadTicket ticket = redisHelper.getJson(ticketKey, PendingUploadTicket.class)
                .orElseThrow(() -> new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED));

        requireOwnership(fileId, ticket.uploaderId(), ticket.uploaderType(), authAccount);
        if (ticket.expiresAt() != null && ticket.expiresAt().isBefore(TimeUtils.utcNow())) {
            redisHelper.delete(ticketKey);
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        String stagingBucket = fileProperties.storage().privateBucket();
        String stagingKey = ObjectKeyUtils.toStagingKey(ticket.objectKey());

        // 查询暂存对象元信息并校验实际文件体积
        StoredObjectMeta meta = objectStorageService.headObject(stagingBucket, stagingKey)
                .orElseThrow(() -> {
                    log.warn("确认上传时暂存对象不存在: fileId={}, stagingBucket={}, stagingKey={}",
                            fileId, stagingBucket, stagingKey);
                    return new BusinessException(FileApiCode.FILE_OBJECT_NOT_UPLOADED);
                });
        if (meta.contentLength() <= 0) {
            redisHelper.delete(ticketKey);
            log.warn("暂存对象内容为空，中止上传: fileId={}, stagingBucket={}, stagingKey={}",
                    fileId, stagingBucket, stagingKey);
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "上传文件内容为空");
        }
        long maxSizeBytes = fileProperties.upload().maxSizeBytes(authAccount.accountType());
        if (meta.contentLength() > maxSizeBytes) {
            redisHelper.delete(ticketKey);
            log.warn("上传对象实际大小超限，中止上传: fileId={}, actualSize={}, maxSize={}",
                    fileId, meta.contentLength(), maxSizeBytes);
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        // 按 ETag 条件嗅探暂存对象魔数（暂存对象由私有桶 S3 生命周期自动过期清理）
        FileType expectedType = FileType.requireByMimeType(ticket.contentType());
        FileType verifiedType;
        try {
            verifiedType = fileContentInspector.inspectAndVerify(stagingBucket, stagingKey, expectedType, meta.eTag());
        } catch (BusinessException ex) {
            if (ex.getApiCode() == FileApiCode.FILE_CONTENT_INVALID
                    || ex.getApiCode() == FileApiCode.FILE_TYPE_NOT_SUPPORTED) {
                redisHelper.delete(ticketKey);
            }
            throw ex;
        }

        // 为本次确认生成独立候选目标键，由主键唯一插入选定正式对象，避免并发确认互删已转正文件
        String targetObjectKey = ObjectKeyUtils.generateObjectKey(verifiedType, TimeUtils.utcNow());
        String copiedEtag = objectStorageService.copyObject(
                stagingBucket,
                stagingKey,
                ticket.bucket(),
                targetObjectKey,
                verifiedType.getMimeType(),
                meta.eTag());
        String rawEtag = StringUtils.hasText(copiedEtag) ? copiedEtag : meta.eTag();
        String normalizedEtag = rawEtag != null ? rawEtag.replace("\"", "") : null;

        FileObject fileObject = new FileObject();
        fileObject.setId(fileId);
        fileObject.setCategory(verifiedType.getCategory());
        fileObject.setVisibility(ticket.visibility());
        fileObject.setBucket(ticket.bucket());
        fileObject.setObjectKey(targetObjectKey);
        fileObject.setOriginalName(ticket.originalName());
        fileObject.setContentType(verifiedType.getMimeType());
        fileObject.setFileSize(meta.contentLength());
        fileObject.setEtag(normalizedEtag);
        fileObject.setStatus(FileStatus.AVAILABLE);
        fileObject.setUploaderId(ticket.uploaderId());
        fileObject.setUploaderType(ticket.uploaderType());

        try {
            fileObjectMapper.insert(fileObject);
        } catch (DuplicateKeyException ex) {
            // 并发确认冲突时回查胜出记录，仅清理本次未被采用的候选对象
            FileObject latest = fileObjectMapper.selectById(fileId);
            if (latest == null || !targetObjectKey.equals(latest.getObjectKey())) {
                objectStorageService.deleteObjectQuietly(ticket.bucket(), targetObjectKey);
            }
            if (latest != null && latest.getStatus() == FileStatus.AVAILABLE) {
                redisHelper.delete(ticketKey);
                log.debug("并发确认已完成，回查幂等返回: fileId={}", fileId);
                return FileObjectVO.of(latest, resolveAccessUrl(latest, authAccount.isAdminAccount()));
            }
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        } catch (RuntimeException ex) {
            // 仅在可明确确认该候选对象未被落库采用时补偿清理；提交结果未知时保留对象防止误删
            cleanupUnadoptedCandidateObject(fileId, ticket.bucket(), targetObjectKey);
            throw ex;
        }

        redisHelper.delete(ticketKey);
        log.info("文件上传确认并转正完成: fileId={}, uploaderId={}, contentType={}, fileSize={}, objectKey={}",
                fileId, authAccount.accountId(), verifiedType.getMimeType(),
                meta.contentLength(), targetObjectKey);

        return FileObjectVO.of(fileObject, resolveAccessUrl(fileObject, authAccount.isAdminAccount()));
    }

    private void cleanupUnadoptedCandidateObject(Long fileId, String bucket, String candidateObjectKey) {
        try {
            FileObject latest = fileObjectMapper.selectById(fileId);
            if (latest == null || !candidateObjectKey.equals(latest.getObjectKey())) {
                objectStorageService.deleteObjectQuietly(bucket, candidateObjectKey);
            }
        } catch (RuntimeException probeEx) {
            log.warn("无法确认文件转正落库结果，暂保留候选对象避免误删: fileId={}, bucket={}, objectKey={}",
                    fileId, bucket, candidateObjectKey, probeEx);
        }
    }

    private void requireOwnership(
            Long fileId,
            Long ownerId,
            com.nep.yozora.common.core.context.AccountType ownerType,
            AuthAccount authAccount) {
        if (!authAccount.accountId().equals(ownerId) || authAccount.accountType() != ownerType) {
            log.warn("无权限确认他人文件上传: fileId={}, operatorId={}, operatorType={}, ownerId={}, ownerType={}",
                    fileId, authAccount.accountId(), authAccount.accountType(), ownerId, ownerType);
            throw new BusinessException(ApiCode.FORBIDDEN, "无权限操作该文件");
        }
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
