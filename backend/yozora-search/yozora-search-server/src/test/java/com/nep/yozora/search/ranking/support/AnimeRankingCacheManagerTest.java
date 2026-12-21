package com.nep.yozora.search.ranking.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.common.model.doc.AnimeEsDocument;
import com.nep.yozora.search.config.properties.SearchRankingProperties;
import com.nep.yozora.search.ranking.model.dto.AnimeRankingCacheSnapshot;
import com.nep.yozora.search.ranking.model.enums.AnimeRankingType;

@ExtendWith(MockitoExtension.class)
class AnimeRankingCacheManagerTest {

    @Mock
    private RedisHelper redisHelper;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private AnimeRankingCacheManager cacheManager;

    @BeforeEach
    void setUp() {
        SearchRankingProperties props = new SearchRankingProperties(
                Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofDays(30), 100, 20);
        cacheManager = new AnimeRankingCacheManager(redisHelper, props);
    }

    @Test
    void currentVersionReturnsZeroWhenMissingAndDegradesOnRedisError() {
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(SearchRedisConstants.ANIME_RANKING_VERSION_KEY)).thenReturn(null);

        assertThat(cacheManager.currentVersion()).isZero();

        when(valueOps.get(SearchRedisConstants.ANIME_RANKING_VERSION_KEY))
                .thenThrow(new RuntimeException("redis down"));
        assertThat(cacheManager.currentVersion()).isEqualTo(-1L);
        assertThat(cacheManager.getSnapshot(-1L, AnimeRankingType.HOT, null)).isEmpty();
        verify(redisHelper, never()).getJson(any(), eq(AnimeRankingCacheSnapshot.class));
    }

    @Test
    void putSnapshotUsesShorterTtlForEmptyRankingAndNormalTtlForNonEmpty() {
        AnimeRankingCacheSnapshot empty = new AnimeRankingCacheSnapshot(OffsetDateTime.now(), List.of());
        cacheManager.putSnapshot(2L, AnimeRankingType.SCORE, 1L, empty);
        verify(redisHelper).setJson("yozora:search:ranking:anime:v2:SCORE:1", empty, Duration.ofMinutes(1));

        AnimeRankingCacheSnapshot nonEmpty = new AnimeRankingCacheSnapshot(
                OffsetDateTime.now(),
                List.of(AnimeEsDocument.builder().id(10L).title("测试番").build()));
        cacheManager.putSnapshot(2L, AnimeRankingType.HOT, null, nonEmpty);
        verify(redisHelper).setJson("yozora:search:ranking:anime:v2:HOT:all", nonEmpty, Duration.ofMinutes(5));
    }

    @Test
    void evictAllIncrementsVersionKeyWithTtl() {
        when(redisHelper.increment(SearchRedisConstants.ANIME_RANKING_VERSION_KEY, 1L, Duration.ofDays(30)))
                .thenReturn(3L);

        assertThat(cacheManager.evictAll()).isEqualTo(3L);
    }
}
