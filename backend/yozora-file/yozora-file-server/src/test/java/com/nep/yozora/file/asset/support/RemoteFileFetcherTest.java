package com.nep.yozora.file.asset.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.time.Duration;
import java.util.List;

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
    }
}
