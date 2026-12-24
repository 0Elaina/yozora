package com.nep.yozora.file.api.model.event;

import java.util.List;

/**
 * 废弃媒体资源异步清理请求事件（上游经 Outbox 投递至文件服务工作交换机）
 *
 * @param fileIds        待逻辑删除的文件资产 ID 列表
 * @param publicPrefixes 待物理清理的公开桶 HLS 目录前缀列表
 */
public record MediaCleanupRequestedEvent(
        List<Long> fileIds,
        List<String> publicPrefixes) {

    public MediaCleanupRequestedEvent {
        fileIds = fileIds == null ? List.of() : List.copyOf(fileIds);
        publicPrefixes = publicPrefixes == null ? List.of() : List.copyOf(publicPrefixes);
    }
}
