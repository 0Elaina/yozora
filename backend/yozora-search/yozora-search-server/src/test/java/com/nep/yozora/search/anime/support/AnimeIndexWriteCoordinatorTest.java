package com.nep.yozora.search.anime.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.search.api.constants.SearchApiCode;
import com.nep.yozora.search.common.constants.SearchRedisConstants;
import com.nep.yozora.search.config.properties.SearchIndexProperties;

@ExtendWith(MockitoExtension.class)
class AnimeIndexWriteCoordinatorTest {

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock fairLock;

    private AnimeIndexWriteCoordinator coordinator;

    @BeforeEach
    void setUp() {
        SearchIndexProperties props = new SearchIndexProperties(
                "yozora_animes", 100, Duration.ofSeconds(15), Duration.ofDays(7), Duration.ofHours(1));
        coordinator = new AnimeIndexWriteCoordinator(redissonClient, props);
        when(redissonClient.getFairLock(SearchRedisConstants.ANIME_INDEX_WRITE_LOCK_KEY)).thenReturn(fairLock);
    }

    @Test
    void executesAndUnlocksDirectlyWhenFairLockAcquired() throws Exception {
        when(fairLock.tryLock(15_000L, TimeUnit.MILLISECONDS)).thenReturn(true);

        String result = coordinator.execute(() -> "ok");

        assertThat(result).isEqualTo("ok");
        verify(fairLock, never()).isHeldByCurrentThread();
        verify(fairLock).unlock();
    }

    @Test
    void executesInterruptiblyForAsyncCallersWithoutTimeout() throws Exception {
        String result = coordinator.executeInterruptibly(() -> "mq-ok");

        assertThat(result).isEqualTo("mq-ok");
        verify(fairLock).lockInterruptibly();
        verify(fairLock, never()).isHeldByCurrentThread();
        verify(fairLock).unlock();
    }

    @Test
    void throwsUnavailableWhenFairLockWaitTimesOut() throws Exception {
        when(fairLock.tryLock(15_000L, TimeUnit.MILLISECONDS)).thenReturn(false);

        assertThatThrownBy(() -> coordinator.execute(() -> "never"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(SearchApiCode.SEARCH_ENGINE_UNAVAILABLE);

        verify(fairLock, never()).unlock();
    }
}
