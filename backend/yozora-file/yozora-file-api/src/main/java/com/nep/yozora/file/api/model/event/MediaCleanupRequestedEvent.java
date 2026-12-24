package com.nep.yozora.file.api.model.event;

import java.util.List;

/**
 * 废弃媒体资源异步清理请求事件（上游经 Outbox 投递至文件服务工作交换机）
 */
public record MediaCleanupRequestedEvent(
        List<Long> fileIds,
        List<String> publicPrefixes) {

    public MediaCleanupRequestedEvent {
        fileIds = fileIds == null ? List.of() : List.copyOf(fileIds);
        publicPrefixes = publicPrefixes == null ? List.of() : List.copyOf(publicPrefixes);
    }
}
