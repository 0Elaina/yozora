package com.nep.yozora.anime.sync.provider.bangumi;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;

import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.constants.SyncRedisConstants;
import com.nep.yozora.common.core.exception.BusinessException;

@ExtendWith(MockitoExtension.class)
class BangumiAnimeSourceProviderTest {

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RRateLimiter rateLimiter;

    private BangumiAnimeSourceProvider provider;

    @BeforeEach
    void setUp() {
        AnimeSyncProperties props = new AnimeSyncProperties(
                new AnimeSyncProperties.Bangumi(
                        "http://127.0.0.1:1", "YozoraTest/1.0", "",
                        Duration.ofSeconds(1), Duration.ofSeconds(2), "", null),
                null, 2000, 200, 8, Duration.ofMillis(500), "tv", Map.of());
        provider = new BangumiAnimeSourceProvider(props, redissonClient);
    }

    @AfterEach
    void tearDown() {
        provider.destroy();
    }

    @Test
    void rejectsWhenDistributedRateLimiterDeniesPermit() {
        String expectedKey = SyncRedisConstants.bangumiRateLimitKey(500L);
        when(redissonClient.getRateLimiter(expectedKey)).thenReturn(rateLimiter);
        when(rateLimiter.tryAcquire(eq(1L), any(Duration.class))).thenReturn(false);

        assertThatThrownBy(() -> provider.getSubjectDetail("12345"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE);

        verify(rateLimiter).trySetRate(eq(RateType.OVERALL), eq(1L), eq(Duration.ofMillis(500)), eq(Duration.ofHours(1)));
        verify(rateLimiter).tryAcquire(eq(1L), eq(Duration.ofSeconds(2)));
    }

    @Test
    void reinitializesOnceWhenRateLimiterExpiresBeforeAcquire() {
        String expectedKey = SyncRedisConstants.bangumiRateLimitKey(500L);
        when(redissonClient.getRateLimiter(expectedKey)).thenReturn(rateLimiter);
        when(rateLimiter.tryAcquire(anyLong(), any(Duration.class)))
                .thenThrow(new RedisException("ERR RateLimiter is not initialized"))
                .thenReturn(false);

        assertThatThrownBy(() -> provider.getSubjectDetail("12345"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE);

        verify(rateLimiter, times(2)).trySetRate(
                eq(RateType.OVERALL), eq(1L), eq(Duration.ofMillis(500)), eq(Duration.ofHours(1)));
        verify(rateLimiter, times(2)).tryAcquire(eq(1L), eq(Duration.ofSeconds(2)));
    }
}
