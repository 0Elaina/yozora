package com.nep.yozora.common.redis.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

@ExtendWith(MockitoExtension.class)
class DistributedLockHelperTest {

    private static final String LOCK_KEY = "yozora:test:task:lock";

    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;

    private DistributedLockHelper lockHelper;

    @BeforeEach
    void setUp() {
        lockHelper = new DistributedLockHelper(redissonClient);
        lenient().when(redissonClient.getLock(LOCK_KEY)).thenReturn(lock);
    }

    @Test
    void runsActionAndUnlocksDirectlyWithoutRemoteHeldCheck() throws Exception {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        AtomicBoolean executed = new AtomicBoolean(false);

        boolean ran = lockHelper.tryRun(LOCK_KEY, () -> executed.set(true));

        assertThat(ran).isTrue();
        assertThat(executed).isTrue();
        verify(lock, never()).isHeldByCurrentThread();
        verify(lock).unlock();
    }

    @Test
    void skipsActionWhenLockBusy() throws Exception {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);
        AtomicBoolean executed = new AtomicBoolean(false);

        boolean ran = lockHelper.tryRun(LOCK_KEY, () -> executed.set(true));

        assertThat(ran).isFalse();
        assertThat(executed).isFalse();
        verify(lock, never()).unlock();
    }

    @Test
    void unlocksEvenWhenActionThrows() throws Exception {
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);

        assertThatThrownBy(() -> lockHelper.tryRun(LOCK_KEY, () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        verify(lock).unlock();
    }

    @Test
    void unlockQuietlySwallowsExpiredLockException() {
        org.mockito.Mockito.doThrow(new IllegalMonitorStateException("expired")).when(lock).unlock();

        DistributedLockHelper.unlockQuietly(lock, LOCK_KEY);

        verify(lock).unlock();
    }
}
