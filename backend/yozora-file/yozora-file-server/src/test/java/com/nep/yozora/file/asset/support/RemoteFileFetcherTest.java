package com.nep.yozora.file.asset.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.config.properties.FileRemoteImportProperties;

class RemoteFileFetcherTest {

    @Test
    void rejectsNonHttpSchemeAndDisallowedHost() {
        FileRemoteImportProperties props = new FileRemoteImportProperties(
                List.of("lain.bgm.tv"),
                Duration.ofSeconds(5),
                Duration.ofSeconds(15),
                DataSize.ofMegabytes(10),
                3,
                "yozora-file/1.0",
                null,
                null);
        RemoteFileFetcher fetcher = new RemoteFileFetcher(props);

        assertThatThrownBy(() -> fetcher.parseAndValidateUri("file:///etc/passwd"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);

        assertThatThrownBy(() -> fetcher.parseAndValidateUri("https://evil.example.com/a.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);

        assertThatThrownBy(() -> fetcher.parseAndValidateUri("https://user:pass@lain.bgm.tv/pic/a.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);
    }

    @Test
    void identifiesNonPublicIpAddressesForSsrfProtection() throws Exception {
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("127.0.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("10.0.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("172.16.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("192.168.1.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("169.254.169.254"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("100.64.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("fc00::1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("8.8.8.8"))).isFalse();
    }

    @Test
    void wildcardHostMatchingWorksSafely() {
        FileRemoteImportProperties props = new FileRemoteImportProperties(
                List.of("*.bgm.tv"),
                Duration.ofSeconds(5),
                Duration.ofSeconds(15),
                DataSize.ofMegabytes(10),
                3,
                "yozora-file/1.0",
                "127.0.0.1",
                7890);

        assertThat(props.isHostAllowed("lain.bgm.tv")).isTrue();
        assertThat(props.isHostAllowed("bgm.tv")).isFalse();
        assertThat(props.isHostAllowed("evil-bgm.tv")).isFalse();

        // 即使启用代理也禁止直接使用字面量 IP
        RemoteFileFetcher proxyFetcher = new RemoteFileFetcher(props);
        assertThatThrownBy(() -> proxyFetcher.parseAndValidateUri("http://127.0.0.1/pic.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);
        assertThat(RemoteFileFetcher.isIpLiteral("127.0.0.1")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("[::1]")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("2130706433")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("lain.bgm.tv")).isFalse();
    }

    @Test
    void boundedBodySubscriberEnforcesMaxBytesAndCancelsSubscription() {
        BoundedBytesBodySubscriber ok = new BoundedBytesBodySubscriber(5);
        ok.onSubscribe(new Flow.Subscription() {
            @Override
            public void request(long n) {
            }

            @Override
            public void cancel() {
            }
        });
        ok.onNext(List.of(ByteBuffer.wrap(new byte[] { 1, 2, 3 })));
        ok.onNext(List.of(ByteBuffer.wrap(new byte[] { 4, 5 })));
        ok.onComplete();
        assertThat(ok.getBody().toCompletableFuture().join()).containsExactly(1, 2, 3, 4, 5);

        AtomicBoolean cancelled = new AtomicBoolean(false);
        BoundedBytesBodySubscriber overflow = new BoundedBytesBodySubscriber(3);
        overflow.onSubscribe(new Flow.Subscription() {
            @Override
            public void request(long n) {
            }

            @Override
            public void cancel() {
                cancelled.set(true);
            }
        });
        overflow.onNext(List.of(ByteBuffer.wrap(new byte[] { 1, 2, 3, 4 })));
        assertThat(cancelled.get()).isTrue();
        assertThatThrownBy(() -> overflow.getBody().toCompletableFuture().join())
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex.getCause()).getApiCode())
                .isEqualTo(FileApiCode.FILE_SIZE_EXCEEDED);
    }
}
