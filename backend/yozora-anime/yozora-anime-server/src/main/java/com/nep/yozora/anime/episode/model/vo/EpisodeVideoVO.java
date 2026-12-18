package com.nep.yozora.anime.episode.model.vo;

import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;

import lombok.Builder;

/**
 * 管理端分集视频版本视图
 */
@Builder
public record EpisodeVideoVO(
        String id,
        String episodeId,
        String sourceFileId,
        String jobId,
        EpisodeVideoStatus status,
        boolean active,
        Integer durationSeconds,
        Integer sourceWidth,
        Integer sourceHeight,
        String masterPlaylistUrl,
        List<EpisodeVideoVariantVO> variants,
        String errorMessage,
        OffsetDateTime finishedAt,
        OffsetDateTime replacedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public EpisodeVideoVO {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }

    /**
     * 基于分集视频实体与生效标识构造管理端版本视图
     *
     * @param video             分集视频实体
     * @param active            是否为所属分集当前生效播放源
     * @param masterPlaylistUrl 解析后的公开 HLS 主清单地址
     * @param variants          解析后的多清晰度档位视图列表
     * @return 管理端分集视频版本视图
     */
    public static EpisodeVideoVO of(
            EpisodeVideo video,
            boolean active,
            String masterPlaylistUrl,
            List<EpisodeVideoVariantVO> variants) {
        return builder()
                .id(String.valueOf(video.getId()))
                .episodeId(String.valueOf(video.getEpisodeId()))
                .sourceFileId(String.valueOf(video.getSourceFileId()))
                .jobId(String.valueOf(video.getJobId()))
                .status(video.getStatus())
                .active(active)
                .durationSeconds(video.getDurationSeconds())
                .sourceWidth(video.getSourceWidth())
                .sourceHeight(video.getSourceHeight())
                .masterPlaylistUrl(masterPlaylistUrl)
                .variants(variants)
                .errorMessage(video.getErrorMessage())
                .finishedAt(video.getFinishedAt())
                .replacedAt(video.getReplacedAt())
                .createdAt(video.getCreatedAt())
                .updatedAt(video.getUpdatedAt())
                .build();
    }
}
