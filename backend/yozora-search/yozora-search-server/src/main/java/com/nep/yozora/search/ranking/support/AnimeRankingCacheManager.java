package com.nep.yozora.search.ranking.support;

import java.time.Duration;
import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingCacheSnapshot;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧排行榜 Redis 版本化快照缓存管理器
 * 借助轻量递增版本键实现 O(1) 原子全量失效，读取/回填遇 Redis 异常自动静默降级直连 ES
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeRankingCacheManager {

    private static final long CACHE_DISABLED_VERSION = -1L;

    private final RedisHelper redisHelper;
    private final SearchRankingProperties rankingProperties;

    /**
     * 获取当前榜单缓存版本号；Redis 异常时返回 -1 表示本次请求跳过缓存降级直查 ES
     */
    public long currentVersion() {
        try {
            String raw = redisHelper.template().opsForValue().get(SearchRedisConstants.ANIME_RANKING_VERSION_KEY);
            if (!StringUtils.hasText(raw)) {
                return 0L;
            }
            return Long.parseLong(raw.strip());
        } catch (RuntimeException ex) {
            log.warn("读取番剧排行榜缓存版本失败，本次请求降级直查 ES: {}", ex.getMessage());
            return CACHE_DISABLED_VERSION;
        }
    }

    /**
     * 读取指定版本、维度与分类的榜单缓存快照
     */
    public Optional<AnimeRankingCacheSnapshot> getSnapshot(
            long version, AnimeRankingType type, Long categoryId) {
        if (version < 0L) {
            return Optional.empty();
        }
        String key = SearchRedisConstants.animeRankingKey(version, type.name(), categoryId);
        try {
            return redisHelper.getJson(key, AnimeRankingCacheSnapshot.class);
        } catch (RuntimeException ex) {
            log.warn("读取番剧排行榜缓存快照失败，降级回源 ES: key={}, reason={}", key, ex.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 回填榜单快照至 Redis（空榜采用更短 TTL，降低冷启动延迟）
     */
    public void putSnapshot(
            long version, AnimeRankingType type, Long categoryId, AnimeRankingCacheSnapshot snapshot) {
        if (version < 0L || snapshot == null) {
            return;
        }
        String key = SearchRedisConstants.animeRankingKey(version, type.name(), categoryId);
        Duration ttl = snapshot.items() == null || snapshot.items().isEmpty()
                ? rankingProperties.emptyCacheTtl()
                : rankingProperties.cacheTtl();
        try {
            redisHelper.setJson(key, snapshot, ttl);
        } catch (RuntimeException ex) {
            log.warn("写入番剧排行榜缓存快照失败: key={}, reason={}", key, ex.getMessage());
        }
    }

    /**
     * 原子递增榜单缓存版本号，实现全站所有维度与分类榜单缓存 O(1) 逻辑失效
     *
     * @return 递增后的新版本号
     */
    public long evictAll() {
        long newVersion = redisHelper.increment(
                SearchRedisConstants.ANIME_RANKING_VERSION_KEY,
                1L,
                rankingProperties.versionTtl());
        log.info("已递增番剧排行榜缓存版本实现全量失效: newVersion={}", newVersion);
        return newVersion;
    }
}
