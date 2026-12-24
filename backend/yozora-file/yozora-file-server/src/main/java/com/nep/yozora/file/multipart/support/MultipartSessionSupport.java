package com.nep.yozora.file.multipart.support;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.constants.FileRedisConstants;
import com.nep.yozora.file.common.storage.MultipartStorageService;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.multipart.mapper.FileUploadSessionMapper;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class MultipartSessionSupport {
    private final FileUploadSessionMapper fileUploadSessionMapper;
    private final MultipartStorageService multipartStorageService;
    private final DistributedLockHelper distributedLockHelper;
    private final FileProperties fileProperties;

    /**
     * 查询并校验指定分片上传会话的归属权
     *
     * @param sessionId   分片上传会话标识
     * @param authAccount 当前认证账号信息
     * @return 校验通过的分片上传会话实体
     */
    public FileUploadSession requireOwnedSession(Long sessionId, AuthAccount authAccount) {
        FileUploadSession fileUploadSession = fileUploadSessionMapper.selectById(sessionId);
        if (fileUploadSession == null) {
            throw new BusinessException(FileApiCode.FILE_UPLOAD_SESSION_NOT_FOUND);
        }

        if (!fileUploadSession.isOwnedBy(authAccount)) {
            log.warn("无权限操作他人分片上传会话: sessionId={}, operatorId={}, operatorType={}, ownerId={}, ownerType={}", sessionId,
                    authAccount.accountId(), authAccount.accountType(), fileUploadSession.getUploaderId(),
                    fileUploadSession.getUploaderType());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权限操作该分片上传会话");
        }
        return fileUploadSession;
    }

    /**
     * 物理删除仍处于进行中的分片上传会话记录（已转正会话不受影响）
     *
     * @param sessionId 分片上传会话标识
     * @return 实际删除的记录行数
     */
    public int deleteInitiatedSession(Long sessionId) {
        return fileUploadSessionMapper.delete(new LambdaQueryWrapper<FileUploadSession>()
                .eq(FileUploadSession::getId, sessionId)
                .eq(FileUploadSession::getStatus, UploadSessionStatus.INITIATED));
    }

    /**
     * 按需静默中止远端未完成分片上传并物理删除进行中的本地会话记录
     *
     * @param session     分片上传会话实体
     * @param abortRemote 是否同步中止远端对象存储的分片上传任务
     */
    public void abortAndDeleteSession(FileUploadSession session, boolean abortRemote) {
        if (abortRemote) {
            abortRemoteQuietly(session);
        }
        int deleted = deleteInitiatedSession(session.getId());
        if (deleted > 0) {
            log.warn("分片上传会话已清理删除: sessionId={}, objectKey={}, abortRemote={}",
                    session.getId(), session.getObjectKey(), abortRemote);
        }
    }

    /**
     * 静默中止对象存储侧的分片上传任务并忽略非致命异常
     *
     * @param session 分片上传会话实体
     */
    public void abortRemoteQuietly(FileUploadSession session) {
        try {
            multipartStorageService.abortMultipartUpload(
                    session.getBucket(),
                    session.getObjectKey(),
                    session.getUploadId());
        } catch (RuntimeException ex) {
            log.warn("静默中止 S3 分片上传会话失败: sessionId={}, bucket={}, objectKey={}, uploadId={}",
                    session.getId(), session.getBucket(), session.getObjectKey(), session.getUploadId(), ex);
        }
    }

    /**
     * 定时物理清理已过宽限期的历史分片会话记录（未合并分片交由私有桶 S3 生命周期自动中止回收）
     */
    @Scheduled(cron = "${yozora.file.cleanup.cron}")
    public void cleanupExpiredSessions() {
        if (!Boolean.TRUE.equals(fileProperties.cleanup().enabled())) {
            return;
        }
        distributedLockHelper.tryRun(FileRedisConstants.SESSION_CLEANUP_LOCK_KEY, () -> {
            OffsetDateTime cutoff = TimeUtils.utcNow().minus(fileProperties.cleanup().deleteGracePeriod());
            LambdaQueryWrapper<FileUploadSession> wrapper = new LambdaQueryWrapper<FileUploadSession>()
                    .select(FileUploadSession::getId)
                    .lt(FileUploadSession::getExpiresAt, cutoff)
                    .orderByAsc(FileUploadSession::getExpiresAt);
            List<Long> expiredIds = PageUtils.selectLimit(
                    fileUploadSessionMapper, wrapper, fileProperties.cleanup().batchSize())
                    .stream()
                    .map(FileUploadSession::getId)
                    .toList();
            if (!expiredIds.isEmpty()) {
                int deleted = fileUploadSessionMapper.deleteByIds(expiredIds);
                log.info("已物理清理过期分片上传会话记录: deleted={}", deleted);
            }
        });
    }
}
