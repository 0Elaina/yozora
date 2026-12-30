package com.nep.yozora.user.oauth.provider;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.nep.yozora.user.config.properties.OAuthProperties;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * 统一管理 OAuth 出站 Apache HttpClient 5 连接池与可选代理配置
 */
@Slf4j
@Component
public class OAuthRestClientHolder {
    private final CloseableHttpClient httpClient;
    private final RestClient restClient;

    public OAuthRestClientHolder(OAuthProperties properties) {
        Timeout connectTimeout = Timeout.of(properties.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        Timeout readTimeout = Timeout.of(properties.readTimeout().toMillis(), TimeUnit.MILLISECONDS);

        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(connectTimeout)
                        .setSocketTimeout(readTimeout)
                        .build())
                .build();

        HttpClientBuilder httpBuilder = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(connectTimeout)
                        .setResponseTimeout(readTimeout)
                        .build())
                .disableCookieManagement();

        if (properties.hasProxy()) {
            httpBuilder.setProxy(new HttpHost(properties.proxyHost().strip(), properties.proxyPort()));
        }

        this.httpClient = httpBuilder.build();
        this.restClient = RestClient.builder()
                .requestFactory(new HttpComponentsClientHttpRequestFactory(this.httpClient))
                .defaultHeader(HttpHeaders.USER_AGENT, "yozora-user/1.0")
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    public RestClient restClient() {
        return restClient;
    }

    @PreDestroy
    public void destroy() {
        try {
            httpClient.close();
        } catch (IOException ex) {
            log.warn("关闭 OAuth HttpClient 连接池失败", ex);
        }
    }
}
