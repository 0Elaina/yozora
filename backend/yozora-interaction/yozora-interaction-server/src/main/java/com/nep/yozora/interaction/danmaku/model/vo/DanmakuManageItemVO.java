package com.nep.yozora.interaction.danmaku.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.Builder;

/**
 * 弹幕治理分页列表项视图
 */
@Builder
public record DanmakuManageItemVO(
        String id,
        String animeId,
        String animeTitle,
        String episodeId,
        EpisodeType episodeType,
        String episodeNumber,
        String episodeTitle,
        String userId,
        String username,
        String nickname,
        int timeMs,
        DanmakuMode mode,
        String color,
        String content,
        DanmakuStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static DanmakuManageItemVO of(
            Danmaku danmaku,
            AnimeInternalSummaryDTO anime,
            EpisodeInternalSummaryDTO episode,
            UserSummaryDTO user) {
        return DanmakuManageItemVO.builder()
                .id(String.valueOf(danmaku.getId()))
                .animeId(String.valueOf(danmaku.getAnimeId()))
                .animeTitle(anime != null ? anime.title() : null)
                .episodeId(String.valueOf(danmaku.getEpisodeId()))
                .episodeType(episode != null ? episode.episodeType() : null)
                .episodeNumber(episode != null ? episode.episodeNumber() : null)
                .episodeTitle(episode != null ? episode.title() : null)
                .userId(String.valueOf(danmaku.getUserId()))
                .username(user != null ? user.username() : null)
                .nickname(user != null ? user.nickname() : null)
                .timeMs(danmaku.getTimeMs())
                .mode(danmaku.getMode())
                .color(danmaku.getColor())
                .content(danmaku.getContent())
                .status(danmaku.getStatus())
                .createdAt(danmaku.getCreatedAt())
                .updatedAt(danmaku.getUpdatedAt())
                .build();
    }
}
