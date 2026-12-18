package com.nep.yozora.anime.catalog.constants;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import com.nep.yozora.anime.common.constants.AnimeRedisConstants;

/**
 * 番剧目录子域 Redis 缓存键常量与构造工具
 */
public final class CatalogRedisConstants {

    private CatalogRedisConstants() {
    }

    /** C 端放送日历缓存键 */
    public static final String CALENDAR_KEY = AnimeRedisConstants.key("catalog", "calendar");

    /**
     * 构造 C 端番剧详情缓存键
     *
     * @param animeId 番剧主键 ID
     * @return 完整 Redis 键
     */
    public static String detailKey(Long animeId) {
        return AnimeRedisConstants.key("catalog", "detail", animeId);
    }

    /**
     * 构造单部番剧变更时需要清理的公开缓存键集合（含放送日历与该番剧详情）
     *
     * @param animeId 番剧主键 ID
     * @return 待清理的缓存键列表
     */
    public static List<String> publicKeys(Long animeId) {
        if (animeId == null) {
            return List.of(CALENDAR_KEY);
        }
        return List.of(CALENDAR_KEY, detailKey(animeId));
    }

    /**
     * 构造多部番剧变更时需要清理的公开缓存键集合（含放送日历与各番剧详情）
     *
     * @param animeIds 番剧主键 ID 集合
     * @return 待清理的缓存键列表
     */
    public static List<String> publicKeys(Collection<Long> animeIds) {
        List<String> keys = new ArrayList<>();
        keys.add(CALENDAR_KEY);
        if (animeIds != null) {
            animeIds.stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .map(CatalogRedisConstants::detailKey)
                    .forEach(keys::add);
        }
        return keys;
    }
}
