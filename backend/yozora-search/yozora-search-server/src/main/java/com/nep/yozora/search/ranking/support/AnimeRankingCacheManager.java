package com.nep.yozora.search.ranking.support;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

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
 * 采用全局唯一的随机代次标识，避免版本键过期后回绕复用到旧版本快照；
 * 读取与回填遇 Redis 异常自动降级直连 ES
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnimeRankingCacheManager {

    private final RedisHelper redisHelper;
    private final SearchRankingProperties rankingProperties;

    /**
     * 获取当前榜单缓存代次标识；版本键不存在时以随机 UUID 原子初始化并写入 TTL，
     * Redis 异常时返回 null 表示本次请求跳过缓存降级直查 ES
     */
    public String currentVersion() {
        try {
            var ops = redisHelper.template().opsForValue();
            String raw = ops.get(SearchRedisConstants.ANIME_RANKING_VERSION_KEY);
            if (StringUtils.hasText(raw)) {
                return raw.strip();
            }
            String candidate = newVersionToken();
            Boolean created = ops.setIfAbsent(
                    SearchRedisConstants.ANIME_RANKING_VERSION_KEY,
                    candidate,
                    rankingProperties.versionTtl());
            if (Boolean.TRUE.equals(created)) {
                return candidate;
            }
            String existing = ops.get(SearchRedisConstants.ANIME_RANKING_VERSION_KEY);
            return StringUtils.hasText(existing) ? existing.strip() : null;
        } catch (RuntimeException ex) {
            log.warn("读取番剧排行榜缓存代次失败，本次请求降级直查 ES: {}", ex.getMessage());
            return null;
        }
    }

    /**
     * 读取指定代次、维度与分类的榜单缓存快照
     */
    public Optional<AnimeRankingCacheSnapshot> getSnapshot(
            String version, AnimeRankingType type, Long categoryId) {
        if (!StringUtils.hasText(version)) {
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
            String version, AnimeRankingType type, Long categoryId, AnimeRankingCacheSnapshot snapshot) {
        if (!StringUtils.hasText(version) || snapshot == null) {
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
     * 原子写入全新全局唯一代次标识并刷新版本键 TTL，实现全站所有维度与分类榜单缓存 O(1) 逻辑失效
     *
     * @return 新缓存代次标识
     */
    public String evictAll() {
        String newVersion = newVersionToken();
        redisHelper.template().opsForValue().set(
                SearchRedisConstants.ANIME_RANKING_VERSION_KEY,
                newVersion,
                rankingProperties.versionTtl());
        log.info("已切换番剧排行榜缓存代次实现全量失效: newVersion={}", newVersion);
        return newVersion;
    }

    private String newVersionToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
