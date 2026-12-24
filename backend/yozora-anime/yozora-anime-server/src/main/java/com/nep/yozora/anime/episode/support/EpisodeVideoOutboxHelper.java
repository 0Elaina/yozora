package com.nep.yozora.anime.episode.support;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.event.MediaCleanupRequestedEvent;
import com.nep.yozora.file.api.model.event.VideoTranscodeRequestedEvent;

import lombok.RequiredArgsConstructor;

/**
 * 分集视频 Outbox 事件发布助手
 * 统一封装 HLS 输出目录前缀生成及转码请求、媒体清理事件的事务内发件箱写入
 */
@Component
@RequiredArgsConstructor
public class EpisodeVideoOutboxHelper {

    private final OutboxPublisher outboxPublisher;

    /**
     * 按分集视频主键与创建时间生成确定性 HLS 输出目录前缀（固定以 / 结尾）
     *
     * @param videoId   分集视频主键 ID
     * @param timestamp 创建时间 (UTC)
     * @return HLS 输出目录前缀
     */
    public String generateHlsOutputPrefix(Long videoId, OffsetDateTime timestamp) {
        String yearMonth = timestamp.format(TimeUtils.YEAR_MONTH_FORMATTER);
        return "hls/" + yearMonth + "/" + videoId + "/";
    }

    /**
     * 在当前事务内写入视频 HLS 转码请求 Outbox 事件
     *
     * @param videoId      分集视频主键 ID
     * @param attempt      当前转码尝试版本号
     * @param sourceFileId 私有视频原片资产 ID
     * @param outputPrefix 公开桶 HLS 输出目录前缀
     */
    public void publishTranscodeRequested(Long videoId, int attempt, Long sourceFileId, String outputPrefix) {
        outboxPublisher.publish(
                FileEventConstants.WORK_EXCHANGE,
                FileEventConstants.ROUTING_KEY_VIDEO_HLS_REQUEST,
                FileEventConstants.EVENT_TYPE_VIDEO_TRANSCODE_REQUESTED,
                new VideoTranscodeRequestedEvent(videoId, attempt, sourceFileId, outputPrefix));
    }

    /**
     * 在当前事务内写入废弃媒体资源清理 Outbox 事件
     *
     * @param fileIds        无其他引用的废弃原片 ID 集合
     * @param publicPrefixes 待物理清理的公开桶 HLS 目录前缀集合
     */
    public void publishMediaCleanupRequested(Collection<Long> fileIds, Collection<String> publicPrefixes) {
        List<Long> validFileIds = fileIds == null
                ? List.of()
                : fileIds.stream().filter(Objects::nonNull).distinct().toList();
        List<String> validPrefixes = publicPrefixes == null
                ? List.of()
                : publicPrefixes.stream().filter(StringUtils::hasText).map(String::strip).distinct().toList();
        if (validFileIds.isEmpty() && validPrefixes.isEmpty()) {
            return;
        }
        outboxPublisher.publish(
                FileEventConstants.WORK_EXCHANGE,
                FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST,
                FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED,
                new MediaCleanupRequestedEvent(validFileIds, validPrefixes, TimeUtils.utcNow()));
    }
}
