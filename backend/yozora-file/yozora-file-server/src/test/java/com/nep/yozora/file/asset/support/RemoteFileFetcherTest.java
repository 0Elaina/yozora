package com.nep.yozora.file.asset.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.config.properties.FileRemoteImportProperties;

class RemoteFileFetcherTest {

    @Test
    void rejectsNonHttpSchemeDisallowedHostAndUserInfo() {
        FileRemoteImportProperties props = new FileRemoteImportProperties(
                List.of("lain.bgm.tv"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(10),
                DataSize.ofMegabytes(10),
                3,
                "yozora-file/1.0");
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
    void identifiesNonPublicIpAddressesAndBlocksLocalhostInDnsResolver() throws Exception {
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("127.0.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("10.0.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("172.16.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("192.168.1.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("169.254.169.254"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("100.64.0.1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("fc00::1"))).isTrue();
        assertThat(RemoteFileFetcher.isNonPublicAddress(InetAddress.getByName("8.8.8.8"))).isFalse();

        // 即使把 localhost 误加入白名单，连接层 DNS 解析器也会拦截回环地址
        FileRemoteImportProperties localhostProps = new FileRemoteImportProperties(
                List.of("localhost"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(10),
                DataSize.ofMegabytes(10),
                3,
                "yozora-file/1.0");
        RemoteFileFetcher fetcher = new RemoteFileFetcher(localhostProps);
        assertThatThrownBy(() -> fetcher.resolveSafePublicAddresses("localhost"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);
    }

    @Test
    void wildcardHostMatchingAndIpLiteralBlockingWorkSafely() {
        FileRemoteImportProperties props = new FileRemoteImportProperties(
                List.of("*.bgm.tv"),
                Duration.ofSeconds(3),
                Duration.ofSeconds(10),
                DataSize.ofMegabytes(10),
                3,
                "yozora-file/1.0");

        assertThat(props.isHostAllowed("lain.bgm.tv")).isTrue();
        assertThat(props.isHostAllowed("bgm.tv")).isFalse();
        assertThat(props.isHostAllowed("evil-bgm.tv")).isFalse();

        RemoteFileFetcher fetcher = new RemoteFileFetcher(props);
        assertThatThrownBy(() -> fetcher.parseAndValidateUri("http://127.0.0.1/pic.jpg"))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_URL_INVALID);
        assertThat(RemoteFileFetcher.isIpLiteral("127.0.0.1")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("[::1]")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("2130706433")).isTrue();
        assertThat(RemoteFileFetcher.isIpLiteral("lain.bgm.tv")).isFalse();
    }

    @Test
    void cancelsRequestImmediatelyOnSizeOverflowOrDeadlineExceeded() {
        AtomicBoolean cancelledOnSize = new AtomicBoolean(false);
        byte[] oversized = new byte[128];
        long futureDeadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();

        assertThatThrownBy(() -> RemoteFileFetcher.readBoundedBytes(
                new ByteArrayInputStream(oversized), 64, futureDeadline, () -> {
                    cancelledOnSize.set(true);
                    return true;
                }))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_SIZE_EXCEEDED);
        assertThat(cancelledOnSize).isTrue();

        AtomicBoolean cancelledOnTimeout = new AtomicBoolean(false);
        long expiredDeadline = System.nanoTime() - 1L;
        assertThatThrownBy(() -> RemoteFileFetcher.readBoundedBytes(
                new ByteArrayInputStream(new byte[16]), 64, expiredDeadline, () -> {
                    cancelledOnTimeout.set(true);
                    return true;
                }))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(FileApiCode.FILE_REMOTE_FETCH_FAILED);
        assertThat(cancelledOnTimeout).isTrue();
    }
}
