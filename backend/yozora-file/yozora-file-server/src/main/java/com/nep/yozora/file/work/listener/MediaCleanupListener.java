package com.nep.yozora.file.work.listener;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.file.api.model.event.MediaCleanupRequestedEvent;
import com.nep.yozora.file.asset.service.FileAssetService;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.work.constants.FileWorkMqConstants;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 废弃媒体资源异步清理监听器
 * 幂等执行原片资产逻辑删除与受安全前缀护栏保护的公开桶 HLS 目录物理清理
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MediaCleanupListener {

    private final FileAssetService fileAssetService;
    private final StorageTransferService storageTransferService;
    private final FileProperties fileProperties;

    @RabbitListener(queues = FileWorkMqConstants.MEDIA_CLEANUP_QUEUE)
    public void onMediaCleanupRequested(MediaCleanupRequestedEvent event) {
        if (event == null) {
            log.warn("忽略空的媒体清理请求消息");
            return;
        }

        List<Long> fileIds = event.fileIds().stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .toList();
        if (!fileIds.isEmpty()) {
            fileAssetService.batchSoftDeleteFilesBefore(fileIds, event.requestedAt());
        }

        Set<String> safePrefixes = new LinkedHashSet<>();
        for (String rawPrefix : event.publicPrefixes()) {
            try {
                safePrefixes.add(ObjectKeyUtils.normalizeHlsOutputPrefix(rawPrefix));
            } catch (IllegalArgumentException ex) {
                log.warn("跳过不符合 HLS 安全护栏的清理目录前缀: prefix={}", rawPrefix, ex);
            }
        }

        String publicBucket = fileProperties.storage().publicBucket();
        for (String prefix : safePrefixes) {
            storageTransferService.deleteByPrefix(publicBucket, prefix);
        }

        if (!fileIds.isEmpty() || !safePrefixes.isEmpty()) {
            log.info("废弃媒体资源异步清理完成: fileCount={}, prefixCount={}", fileIds.size(), safePrefixes.size());
        }
    }
}
