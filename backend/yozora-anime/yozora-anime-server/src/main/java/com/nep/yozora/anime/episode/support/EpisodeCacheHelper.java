package com.nep.yozora.anime.episode.support;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.episode.constants.EpisodeRedisConstants;
import com.nep.yozora.common.redis.helper.RedisHelper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class EpisodeCacheHelper {
    private final RedisHelper redisHelper;

    /**
     * 按单个番剧清理剧集相关缓存
     *
     * @param animeId      番剧ID
     * @param episodeIds   剧集ID集合
     * @param evictCatalog 是否同时清理目录公开缓存
     */
    public void evictByAnime(Long animeId, Collection<Long> episodeIds, boolean evictCatalog) {
        // 统一委托给批量清理方法
        evictByAnimes(animeId == null ? List.of() : List.of(animeId), episodeIds, evictCatalog);
    }

    /**
     * 按多个番剧批量清理剧集相关缓存
     *
     * @param animeIds     番剧ID集合
     * @param episodeIds   剧集ID集合
     * @param evictCatalog 是否同时清理目录公开缓存
     */
    public void evictByAnimes(Collection<Long> animeIds, Collection<Long> episodeIds, boolean evictCatalog) {
        // 收集待删除的缓存键并保持去重
        Set<String> keys = new LinkedHashSet<>();
        if (animeIds != null && !animeIds.isEmpty()) {
            // 过滤空值并去重番剧ID
            List<Long> distinctIds = animeIds.stream().filter(Objects::nonNull).distinct().toList();
            if (!distinctIds.isEmpty()) {
                // 组装剧集列表缓存键
                distinctIds.forEach(id -> {
                    String key = EpisodeRedisConstants.listKey(id);
                    keys.add(key);
                });

                // 按需补充目录公开缓存键
                if (evictCatalog) {
                    keys.addAll(CatalogRedisConstants.publicKeys(distinctIds));
                }
            }
        }

        if (episodeIds != null && !episodeIds.isEmpty()) {
            // 过滤空值并去重剧集ID
            List<Long> distinctIds = episodeIds.stream().distinct().filter(Objects::nonNull).toList();
            distinctIds.forEach(id -> {
                keys.add(EpisodeRedisConstants.detailKey(id));
                keys.add(EpisodeRedisConstants.playKey(id));
            });
        }

        // 批量删除缓存
        if (!keys.isEmpty()) {
            redisHelper.delete(keys);
        }
    }
}