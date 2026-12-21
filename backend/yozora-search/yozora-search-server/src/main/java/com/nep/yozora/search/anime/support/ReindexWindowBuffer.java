package com.nep.yozora.search.anime.support;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

import lombok.RequiredArgsConstructor;

/**
 * 全量重建窗口期变更 ID 缓冲器（防止切别名瞬间丢失并发抵达的 MQ 增量变更）
 */
@Component
@RequiredArgsConstructor
public class ReindexWindowBuffer {

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> DRAIN_SET_SCRIPT = RedisScript.of("""
            local members = redis.call('SMEMBERS', KEYS[1])
            if #members > 0 then
                redis.call('DEL', KEYS[1])
            end
            return members
            """, List.class);

    private final RedisHelper redisHelper;
    private final RedissonClient redissonClient;
    private final SearchIndexProperties indexProperties;

    /**
     * 若当前存在在途全量重建任务，则记录变更番剧 ID 待切别名后补刷
     *
     * @param animeIds 变更番剧 ID 集合
     */
    public void recordIfReindexing(Collection<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return;
        }
        if (!redissonClient.getLock(SearchRedisConstants.ANIME_REINDEX_LOCK_KEY).isLocked()) {
            return;
        }
        String[] values = animeIds.stream()
                .filter(Objects::nonNull)
                .map(String::valueOf)
                .distinct()
                .toArray(String[]::new);
        if (values.length == 0) {
            return;
        }
        redisHelper.template().opsForSet().add(SearchRedisConstants.ANIME_REINDEX_WINDOW_IDS_KEY, values);
        redisHelper.template().expire(
                SearchRedisConstants.ANIME_REINDEX_WINDOW_IDS_KEY, indexProperties.windowBufferTtl());
    }

    /**
     * 清空历史窗口期缓冲集合
     */
    public void clear() {
        redisHelper.delete(SearchRedisConstants.ANIME_REINDEX_WINDOW_IDS_KEY);
    }

    /**
     * 原子读取并清空窗口期累积的所有待补刷番剧 ID
     *
     * @return 待补刷番剧 ID 集合
     */
    public Set<Long> drain() {
        List<?> rawMembers = redisHelper.template().execute(
                DRAIN_SET_SCRIPT,
                List.of(SearchRedisConstants.ANIME_REINDEX_WINDOW_IDS_KEY));
        if (rawMembers == null || rawMembers.isEmpty()) {
            return Set.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Object member : rawMembers) {
            if (member != null) {
                ids.add(Long.parseLong(String.valueOf(member)));
            }
        }
        return ids;
    }
}
