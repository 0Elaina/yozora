package com.nep.yozora.file.multipart.support;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.storage.MultipartStorageService;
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

    /**
     * 查询并校验指定分片上传会话的归属权
     *
     * @param sessionId   分片上传会话标识
     * @param authAccount 当前认证账号信息
     * @return 校验通过的分片上传会话实体
     */
    public FileUploadSession requireOwnedSession(Long sessionId, AuthAccount authAccount) {
        // 查询上传会话并校验是否存在
        FileUploadSession fileUploadSession = fileUploadSessionMapper.selectById(sessionId);
        if (fileUploadSession == null) {
            throw new BusinessException(FileApiCode.FILE_UPLOAD_SESSION_NOT_FOUND);
        }

        // 校验当前操作账号是否为该会话的创建者
        if (!fileUploadSession.isOwnedBy(authAccount)) {
            log.warn("无权限操作他人分片上传会话: sessionId={}, operatorId={}, operatorType={}, ownerId={}, ownerType={}", sessionId,
                    authAccount.accountId(), authAccount.accountType(), fileUploadSession.getUploaderId(),
                    fileUploadSession.getUploaderType());
            throw new BusinessException(ApiCode.FORBIDDEN, "无权限操作该分片上传会话");
        }
        return fileUploadSession;
    }

    /**
     * 将处于已初始化状态的上传会话CAS更新为目标终态
     *
     * @param sessionId    分片上传会话标识
     * @param targetStatus 目标终态状态
     * @param now          当前时间戳
     * @return 受影响的数据库记录行数
     */
    public int markTerminalStatus(Long sessionId, UploadSessionStatus targetStatus, OffsetDateTime now) {
        // 仅当会话当前处于已初始化状态时更新为目标终态与更新时间
        return markTerminalStatus(List.of(sessionId), targetStatus, now);
    }

    /**
     * 批量将处于已初始化状态的上传会话 CAS 更新为目标终态
     *
     * @param sessionIds   分片上传会话标识集合
     * @param targetStatus 目标终态状态
     * @param now          当前时间戳
     * @return 受影响的数据库记录行数
     */
    public int markTerminalStatus(Collection<Long> sessionIds, UploadSessionStatus targetStatus, OffsetDateTime now) {
        // 会话标识集合为空时直接返回
        if (sessionIds == null || sessionIds.isEmpty()) {
            return 0;
        }
        // 仅当会话当前处于已初始化状态时批量更新为目标终态与更新时间
        return fileUploadSessionMapper.update(null, new LambdaUpdateWrapper<FileUploadSession>()
                .in(FileUploadSession::getId, sessionIds)
                .eq(FileUploadSession::getStatus, UploadSessionStatus.INITIATED)
                .set(FileUploadSession::getStatus, targetStatus)
                .set(FileUploadSession::getUpdatedAt, now));
    }

    /**
     * 将分片上传会话标记为已过期并按需清理远端未完成上传任务
     *
     * @param session     分片上传会话实体
     * @param abortRemote 是否同步中止远端对象存储的分片上传任务
     */
    public void expireSession(FileUploadSession session, boolean abortRemote) {
        // 按需静默清理对象存储侧的未完成分片上传
        if (abortRemote) {
            abortRemoteQuietly(session);
        }
        // 将会话状态收敛为已过期并在更新成功时记录日志
        int updated = markTerminalStatus(session.getId(), UploadSessionStatus.EXPIRED, TimeUtils.utcNow());
        if (updated > 0) {
            log.warn("分片上传会话已过期并收敛状态: sessionId={}, objectKey={}, abortRemote={}", session.getId(),
                    session.getObjectKey(), abortRemote);
        }

    }

    /**
     * 静默中止对象存储侧的分片上传任务并忽略非致命异常
     *
     * @param session 分片上传会话实体
     */
    public void abortRemoteQuietly(FileUploadSession session) {
        try {
            // 调用存储服务中止对应的分片上传会话
            multipartStorageService.abortMultipartUpload(session.getBucket(), session.getObjectKey(),
                    session.getUploadId());
        } catch (RuntimeException ex) {
            log.warn("静默中止 S3 分片上传会话失败: sessionId={}, bucket={}, objectKey={}, uploadId={}", session.getId(),
                    session.getBucket(), session.getObjectKey(), session.getUploadId(), ex);
        }
    }

}
