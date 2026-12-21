package com.nep.yozora.file.multipart.task;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.DistributedLockHelper;
import com.nep.yozora.file.common.constants.FileRedisConstants;
import com.nep.yozora.file.common.storage.MultipartStorageService;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.multipart.mapper.FileUploadSessionMapper;
import com.nep.yozora.file.multipart.model.entity.FileUploadSession;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;
import com.nep.yozora.file.multipart.support.MultipartSessionSupport;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "yozora.file.cleanup", name = "enabled", havingValue = "true")
public class MultipartSessionCleanupTask {
    private final FileUploadSessionMapper fileUploadSessionMapper;
    private final MultipartStorageService multipartStorageService;
    private final MultipartSessionSupport multipartSessionSupport;
    private final DistributedLockHelper distributedLockHelper;
    private final FileProperties fileProperties;

    private static final int MAX_CONSECUTIVE_FAILURES = 3;

    /**
     * 定时扫描并清理已过期的分片上传会话
     */
    @Scheduled(cron = "${yozora.file.cleanup.cron}")
    public void cleanup() {
        distributedLockHelper.tryRun(FileRedisConstants.MULTIPART_CLEANUP_LOCK_KEY, this::executeCleanup);
    }

    private void executeCleanup() {
        OffsetDateTime now = TimeUtils.utcNow();
        int batchSize = fileProperties.cleanup().batchSize();

        // 构建查询条件以筛选已过期的初始化状态会话
        LambdaQueryWrapper<FileUploadSession> wrapper = new LambdaQueryWrapper<FileUploadSession>()
                .select(FileUploadSession::getId,
                        FileUploadSession::getBucket,
                        FileUploadSession::getObjectKey,
                        FileUploadSession::getUploadId)
                .eq(FileUploadSession::getStatus, UploadSessionStatus.INITIATED)
                .lt(FileUploadSession::getExpiresAt, now)
                .orderByAsc(FileUploadSession::getExpiresAt);

        // 按批次拉取最先过期的会话列表
        List<FileUploadSession> expiredSessions = PageUtils.selectLimit(fileUploadSessionMapper, wrapper, batchSize);
        if (expiredSessions.isEmpty()) {
            return;
        }

        // 逐个中止远端分片上传任务并收集成功处理的会话标识
        List<Long> abortedIds = new ArrayList<>();
        int consecutiveFailures = 0;
        for (FileUploadSession session : expiredSessions) {
            try {
                multipartStorageService.abortMultipartUpload(
                        session.getBucket(),
                        session.getObjectKey(),
                        session.getUploadId());
                abortedIds.add(session.getId());
                consecutiveFailures = 0;
            } catch (RuntimeException ex) {
                consecutiveFailures++;
                log.warn("清理超时分片上传会话失败，等待下轮调度重试: sessionId={}, bucket={}, objectKey={}", session.getId(),
                        session.getBucket(), session.getObjectKey(), ex);
                // 连续失败达到阈值时提前熔断并结束本轮清理
                if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
                    log.warn("清理超时分片上传会话连续失败达到上限，提前结束本轮调度: consecutiveFailures={}, abortedCount={}",
                            consecutiveFailures, abortedIds.size());
                    break;
                }
            }
        }

        // 批量将远端已中止的本地会话状态收敛为已过期
        int expiredCount = multipartSessionSupport.markTerminalStatus(abortedIds, UploadSessionStatus.EXPIRED, now);
        log.info("已清理超时分片上传会话: scanned={}, aborted={}, expired={}", expiredSessions.size(), abortedIds.size(),
                expiredCount);
    }
}
