package com.nep.yozora.anime.episode.model.vo;

import java.util.List;

import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;

import lombok.Builder;

/**
 * C 端分集公开播放源视图
 */
@Builder
public record EpisodePlayVO(
        String episodeId,
        String animeId,
        Integer durationSeconds,
        Integer sourceWidth,
        Integer sourceHeight,
        String masterPlaylistUrl,
        List<EpisodeVideoVariantVO> variants) {

    public EpisodePlayVO {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }

    /**
     * 基于已上架分集与当前生效视频构造公开播放源视图
     *
     * @param episode           分集实体
     * @param video             当前生效视频实体
     * @param masterPlaylistUrl 解析后的公开 HLS 主清单地址
     * @param variants          解析后的多清晰度档位视图列表
     * @return 公开播放源视图
     */
    public static EpisodePlayVO of(
            Episode episode,
            EpisodeVideo video,
            String masterPlaylistUrl,
            List<EpisodeVideoVariantVO> variants) {
        return builder()
                .episodeId(String.valueOf(episode.getId()))
                .animeId(String.valueOf(episode.getAnimeId()))
                .durationSeconds(video.getDurationSeconds())
                .sourceWidth(video.getSourceWidth())
                .sourceHeight(video.getSourceHeight())
                .masterPlaylistUrl(masterPlaylistUrl)
                .variants(variants)
                .build();
    }
}
