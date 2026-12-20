package com.nep.yozora.interaction.overview.model.vo;

import lombok.Builder;

@Builder
public record AnimeInteractionOverviewVO(
        String animeId,
        int favoriteCount,
        int danmakuCount,
        Boolean favorited,
        LastWatchedVO lastWatched) {

}
