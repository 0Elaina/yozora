package com.nep.yozora.file.multipart.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.model.vo.FileObjectVO;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.MultipartStorageService;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.storage.model.CompletedPartInput;
import com.nep.yozora.file.common.storage.model.StoredObjectMeta;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.multipart.mapper.FileUploadSessionMapper;
import com.nep.yozora.file.multipart.model.dto.CompleteMultipartUploadRequest;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;
import com.nep.yozora.file.multipart.support.MultipartSessionSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分片上传合并与转正服务
 * 负责分片清单校验、对象存储合片、真实体积与魔数防伪校验及短事务落库文件资产
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MultipartCompleteService {
    private final FileUploadSessionMapper fileUploadSessionMapper;
    private final MultipartStorageService multipartStorageService;
    private final ObjectStorageService objectStorageService;
    private final FileContentInspector fileContentInspector;
    private final MultipartSessionSupport multipartSessionSupport;
    private final FileProperties fileProperties;
    private final IdentifierGenerator identifierGenerator;
    private final TransactionTemplate transactionTemplate;
    private final FileAssetService fileAssetService;

    /**
     * 合并已完成的分片并校验内容后转正为可用文件资产（重复调用幂等）
     *
     * @param sessionId   分片上传会话标识
     * @param request     已完成分片列表请求参数
     * @param authAccount 当前认证账号信息
     * @return 转正后的文件对象视图（含私有短效访问链接）
     */
    public FileObjectVO completeUpload(
            Long sessionId,
            CompleteMultipartUploadRequest request,
            AuthAccount authAccount) {
        // 校验会话存在性与发起者归属权
        FileUploadSession session = multipartSessionSupport.requireOwnedSession(sessionId, authAccount);

        // 已完成转正时直接幂等返回对应文件资产
        if (session.getStatus() == UploadSessionStatus.COMPLETED) {
            log.debug("分片上传会话已完成，幂等返回: sessionId={}, fileId={}", sessionId, session.getFileId());
            if (session.getFileId() == null) {
                throw new BusinessException(FileApiCode.FILE_NOT_FOUND);
            }
            return fileAssetService.getFile(session.getFileId());
        }

        if (session.getStatus() == UploadSessionStatus.EXPIRED) {
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        if (session.getStatus() != UploadSessionStatus.INITIATED) {
            log.warn("当前分片上传会话状态不允许确认合片: sessionId={}, status={}", sessionId, session.getStatus());
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        // 会话已超期时收敛为过期并清理远端未合并分片
        if (session.isExpired(TimeUtils.utcNow())) {
            multipartSessionSupport.expireSession(session, true);
            throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
        }

        // 校验分片完整性、序号唯一性并按升序规范化 ETag
        List<CompletedPartInput> completedParts = request.toCompleteParts(session.getTotalParts());

        // 触发对象存储分片合并（网络 I/O 置于数据库事务之外）
        Optional<String> mergedEtagOpt = multipartStorageService.completeMultipartUpload(
                session.getBucket(),
                session.getObjectKey(),
                session.getUploadId(),
                completedParts);

        // 远端会话不存在时先回查数据库与目标对象，区分并发已合片、合片后瞬断可恢复与真实过期
        StoredObjectMeta meta;
        if (mergedEtagOpt.isEmpty()) {
            FileUploadSession latest = fileUploadSessionMapper.selectById(sessionId);
            if (latest != null && latest.getStatus() == UploadSessionStatus.COMPLETED && latest.getFileId() != null) {
                log.debug("并发合片已由其他请求完成，回查幂等返回: sessionId={}, fileId={}", sessionId, latest.getFileId());
                return fileAssetService.getFile(latest.getFileId());
            }
            meta = objectStorageService.headObject(session.getBucket(), session.getObjectKey()).orElse(null);
            if (meta == null) {
                multipartSessionSupport.expireSession(session, false);
                throw new BusinessException(FileApiCode.FILE_UPLOAD_EXPIRED);
            }
            log.warn("远端分片会话已不存在但目标对象已合并，继续执行校验与转正恢复: sessionId={}, bucket={}, objectKey={}",
                    sessionId, session.getBucket(), session.getObjectKey());
        } else {
            // 查询合片后存储对象真实元信息
            meta = objectStorageService.headObject(
                    session.getBucket(),
                    session.getObjectKey())
                    .orElseThrow(() -> {
                        log.error("分片合并后查询存储对象不存在: sessionId={}, bucket={}, objectKey={}",
                                sessionId, session.getBucket(), session.getObjectKey());
                        return new BusinessException(FileApiCode.FILE_STORAGE_UNAVAILABLE, "查询合并后的存储对象失败");
                    });
        }

        // 校验合片后真实体积是否超过配置上限及是否与声明大小严格一致
        long maxFileSizeBytes = fileProperties.multipart().maxFileSize().toBytes();
        if (meta.contentLength() > maxFileSizeBytes) {
            failAndDiscardObject(session);
            log.warn("分片合并后实际大小超限，已清理对象: sessionId={}, actualSize={}, maxSize={}",
                    sessionId, meta.contentLength(), maxFileSizeBytes);
            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
        }

        if (meta.contentLength() <= 0 || meta.contentLength() != session.getFileSize()) {
            failAndDiscardObject(session);
            log.warn("分片合并后实际大小与声明不符，已清理对象: sessionId={}, declaredSize={}, actualSize={}",
                    sessionId, session.getFileSize(), meta.contentLength());
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "上传文件实际大小与声明不符");
        }

        // 基于头部魔数校验真实文件内容是否与声明类型一致
        FileType fileType = FileType.requireByMimeType(session.getContentType());
        FileType verifiedType;
        try {
            verifiedType = fileContentInspector.inspectAndVerify(
                    session.getBucket(),
                    session.getObjectKey(),
                    fileType,
                    meta.eTag());
        } catch (BusinessException ex) {
            if (ex.getApiCode() == FileApiCode.FILE_CONTENT_INVALID
                    || ex.getApiCode() == FileApiCode.FILE_TYPE_NOT_SUPPORTED) {
                failAndDiscardObject(session);
            }
            throw ex;
        }

        // 规范化最终落库 ETag 并组装可用文件资产实体
        String rawEtag = StringUtils.hasText(meta.eTag()) ? meta.eTag() : mergedEtagOpt.orElse(null);
        String normalizedEtag = StringUtils.hasText(rawEtag) ? rawEtag.replace("\"", "") : null;

        FileObject fileObject = new FileObject();
        long fileId = identifierGenerator.nextId(fileObject).longValue();
        fileObject.setId(fileId);
        fileObject.setCategory(verifiedType.getCategory());
        fileObject.setVisibility(FileVisibility.PRIVATE);
        fileObject.setBucket(session.getBucket());
        fileObject.setObjectKey(session.getObjectKey());
        fileObject.setOriginalName(session.getOriginalName());
        fileObject.setContentType(verifiedType.getMimeType());
        fileObject.setFileSize(meta.contentLength());
        fileObject.setEtag(normalizedEtag);
        fileObject.setStatus(FileStatus.AVAILABLE);
        fileObject.setUploaderId(session.getUploaderId());
        fileObject.setUploaderType(session.getUploaderType());

        // 短事务内 CAS 回写会话完成状态并落库文件资产
        OffsetDateTime now = TimeUtils.utcNow();
        FileObject persisted = transactionTemplate.execute(status -> {
            int updated = fileUploadSessionMapper.update(null, new LambdaUpdateWrapper<FileUploadSession>()
                    .eq(FileUploadSession::getId, sessionId)
                    .eq(FileUploadSession::getStatus, UploadSessionStatus.INITIATED)
                    .set(FileUploadSession::getStatus, UploadSessionStatus.COMPLETED)
                    .set(FileUploadSession::getFileId, fileId)
                    .set(FileUploadSession::getUpdatedAt, now));
            if (updated == 0) {
                return null;
            }
            return fileAssetService.createFile(fileObject);
        });

        // 并发状态冲突时回查：若已由其他请求完成则幂等返回，否则清理刚合并的孤儿对象
        if (persisted == null) {
            FileUploadSession latest = fileUploadSessionMapper.selectById(sessionId);
            if (latest != null && latest.getStatus() == UploadSessionStatus.COMPLETED && latest.getFileId() != null) {
                log.debug("并发合片落库已由其他请求完成，回查幂等返回: sessionId={}, fileId={}", sessionId, latest.getFileId());
                return fileAssetService.getFile(latest.getFileId());
            }
            objectStorageService.deleteObjectQuietly(session.getBucket(), session.getObjectKey());
            log.warn("确认合片发生并发状态冲突，已回滚孤儿对象: sessionId={}, latestStatus={}",
                    sessionId, latest != null ? latest.getStatus() : null);
            throw new BusinessException(FileApiCode.FILE_INVALID_STATUS);
        }

        log.info("分片上传合并转正完成: sessionId={}, fileId={}, uploaderId={}, contentType={}, fileSize={}, objectKey={}",
                sessionId, fileId, session.getUploaderId(), verifiedType.getMimeType(),
                meta.contentLength(), session.getObjectKey());

        String accessUrl = objectStorageService.resolveAccessUrl(
                persisted.getStatus(),
                persisted.getVisibility(),
                persisted.getBucket(),
                persisted.getObjectKey(),
                true);
        return FileObjectVO.of(persisted, accessUrl);
    }

    /**
     * 合片后内容校验失败时静默清理对象并将上传会话收敛为失败终态
     *
     * @param session 分片上传会话实体
     */
    private void failAndDiscardObject(FileUploadSession session) {
        objectStorageService.deleteObjectQuietly(session.getBucket(), session.getObjectKey());
        multipartSessionSupport.markTerminalStatus(
                session.getId(),
                UploadSessionStatus.FAILED,
                TimeUtils.utcNow());
    }
}
