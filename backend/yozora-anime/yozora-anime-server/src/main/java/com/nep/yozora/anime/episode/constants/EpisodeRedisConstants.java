package com.nep.yozora.anime.episode.constants;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

public final class EpisodeRedisConstants {
    private EpisodeRedisConstants() {
    }

    public static String listKey(Long animeId) {
        return AnimeRedisConstants.key("episode", "list", animeId);
    }

    public static String detailKey(Long episodeId) {
        return AnimeRedisConstants.key("episode", "detail", episodeId);
    }

    public static String playKey(Long episodeId) {
        return AnimeRedisConstants.key("episode", "play", episodeId);
    }

}
