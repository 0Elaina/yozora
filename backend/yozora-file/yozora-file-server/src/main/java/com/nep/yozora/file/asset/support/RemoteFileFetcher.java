package com.nep.yozora.file.asset.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.concurrent.Cancellable;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.io.SocketConfig;
import org.apache.hc.core5.net.InetAddressUtils;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.config.properties.FileRemoteImportProperties;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * 远程文件安全拉取器（基于 Apache HttpClient 5 直连）
 * 通过自定义 DnsResolver 在连接建立阶段强制执行域名白名单与公网 IP 绑定（防 DNS Rebinding），
 * 超限、超时或重定向时立即调用 request.cancel() 终止传输并释放连接
 */
@Slf4j
@Component
public class RemoteFileFetcher {

    private static final Pattern NUMERIC_HOST_PATTERN = Pattern.compile("^(0x[0-9a-f]+|\\d+)$", Pattern.CASE_INSENSITIVE);
    private static final int STREAM_BUFFER_SIZE = 16 * 1024;

    private final FileRemoteImportProperties properties;
    private final CloseableHttpClient httpClient;
    private final ScheduledExecutorService timeoutScheduler;

    public RemoteFileFetcher(FileRemoteImportProperties properties) {
        this.properties = properties;
        this.timeoutScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "remote-file-fetch-timeout");
            thread.setDaemon(true);
            return thread;
        });
        Timeout connectTimeout = Timeout.of(properties.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        Timeout readTimeout = Timeout.of(properties.readTimeout().toMillis(), TimeUnit.MILLISECONDS);

        DnsResolver safeDnsResolver = new SystemDefaultDnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                return resolveSafePublicAddresses(host);
            }
        };

        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(safeDnsResolver)
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(connectTimeout)
                        .setSocketTimeout(readTimeout)
                        .build())
                .setDefaultSocketConfig(SocketConfig.custom()
                        .setSoTimeout(readTimeout)
                        .build())
                .build();

        this.httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setConnectionRequestTimeout(connectTimeout)
                        .setResponseTimeout(readTimeout)
                        .build())
                .setUserAgent(properties.userAgent())
                .disableRedirectHandling()
                .disableCookieManagement()
                .build();
    }

    @PreDestroy
    void closeClient() {
        timeoutScheduler.shutdownNow();
        try {
            httpClient.close();
        } catch (IOException ex) {
            log.warn("关闭远程文件拉取 HTTP 客户端异常: {}", ex.getMessage());
        }
    }

    /**
     * 安全拉取远程文件字节内容（通过定时器与 HttpClient 原生 cancel 强制约束整次下载总时限）
     *
     * @param rawUrl 远程文件地址
     * @return 下载结果（字节内容与最终路径提取的文件名）
     */
    public RemoteFetchResult fetch(String rawUrl) {
        URI currentUri = parseAndValidateUri(rawUrl);
        int maxBytes = Math.toIntExact(Math.min(properties.maxSize().toBytes(), Integer.MAX_VALUE - 1L));
        long totalTimeoutMillis = Math.max(1L, properties.readTimeout().toMillis());
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(totalTimeoutMillis);

        AtomicReference<HttpGet> activeRequestRef = new AtomicReference<>();
        AtomicBoolean timedOut = new AtomicBoolean(false);
        ScheduledFuture<?> timeoutTask = timeoutScheduler.schedule(() -> {
            timedOut.set(true);
            HttpGet active = activeRequestRef.get();
            if (active != null) {
                active.cancel();
            }
        }, totalTimeoutMillis, TimeUnit.MILLISECONDS);

        try {
            for (int redirectCount = 0; redirectCount <= properties.maxRedirects(); redirectCount++) {
                if (timedOut.get() || System.nanoTime() > deadlineNanos) {
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
                }
                URI requestUri = currentUri;
                HttpGet request = new HttpGet(requestUri);
                activeRequestRef.set(request);
                if (timedOut.get()) {
                    request.cancel();
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
                }
                try {
                    FetchStep step = httpClient.execute(request, response -> {
                        int status = response.getCode();
                        if (isRedirectStatus(status)) {
                            Header location = response.getFirstHeader(HttpHeaders.LOCATION);
                            // 立即中止重定向响应传输，避免 HttpClient 排空可能过大的重定向响应体
                            request.cancel();
                            return FetchStep.redirect(location != null ? location.getValue() : null);
                        }
                        if (status < 200 || status >= 300) {
                            request.cancel();
                            log.warn("拉取远程文件返回非成功状态: url={}, status={}", requestUri, status);
                            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED,
                                    "拉取远程文件失败，远端返回状态码 " + status);
                        }
                        HttpEntity entity = response.getEntity();
                        if (entity == null) {
                            request.cancel();
                            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "远程文件内容为空");
                        }
                        if (entity.getContentLength() > maxBytes) {
                            request.cancel();
                            throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
                        }
                        try (InputStream in = entity.getContent()) {
                            byte[] bytes = readBoundedBytes(in, maxBytes, deadlineNanos, request);
                            return FetchStep.ok(bytes);
                        }
                    });

                    if (step.redirect()) {
                        if (redirectCount >= properties.maxRedirects()) {
                            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向次数过多");
                        }
                        if (!StringUtils.hasText(step.location())) {
                            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向缺少目标地址");
                        }
                        currentUri = parseAndValidateUri(currentUri.resolve(step.location().strip()).toString());
                        continue;
                    }
                    return new RemoteFetchResult(step.content(), extractFilename(currentUri));
                } catch (BusinessException ex) {
                    throw ex;
                } catch (SocketTimeoutException ex) {
                    log.warn("拉取远程文件超时: url={}, timeout={}", currentUri, properties.readTimeout());
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
                } catch (IOException ex) {
                    if (timedOut.get()) {
                        log.warn("拉取远程文件总时限到达已中止连接: url={}, timeout={}", currentUri, properties.readTimeout());
                        throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
                    }
                    BusinessException businessCause = findBusinessCause(ex);
                    if (businessCause != null) {
                        throw businessCause;
                    }
                    log.warn("请求远程文件网络异常: url={}, reason={}", currentUri, ex.getMessage());
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件网络异常");
                } finally {
                    activeRequestRef.compareAndSet(request, null);
                }
            }
            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向次数过多");
        } finally {
            timeoutTask.cancel(false);
            activeRequestRef.set(null);
        }
    }

    /**
     * 解析并校验远程地址合法性（协议、无内嵌凭证、禁止字面量 IP 及域名白名单）
     */
    URI parseAndValidateUri(String rawUrl) {
        if (!StringUtils.hasText(rawUrl)) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID);
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.strip());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID);
        }

        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID, "仅支持 http 或 https 远程文件地址");
        }
        if (StringUtils.hasText(uri.getUserInfo())) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID);
        }
        String host = uri.getHost();
        if (!StringUtils.hasText(host) || isIpLiteral(host)) {
            log.warn("拒绝拉取包含字面量 IP 或空主机的远程文件: host={}", host);
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID, "禁止直接使用 IP 地址拉取远程文件");
        }
        if (!properties.isHostAllowed(host)) {
            log.warn("拒绝拉取非白名单域名远程文件: host={}", host);
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID);
        }
        return uri;
    }

    /**
     * 连接层安全 DNS 解析器：对每次建连解析出的 IP 逐一拦截非公网地址并直接返回已校验地址，防止 DNS Rebinding
     */
    InetAddress[] resolveSafePublicAddresses(String host) throws UnknownHostException {
        if (!StringUtils.hasText(host) || isIpLiteral(host) || !properties.isHostAllowed(host)) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID);
        }
        InetAddress[] addresses = SystemDefaultDnsResolver.INSTANCE.resolve(host);
        if (addresses == null || addresses.length == 0) {
            throw new UnknownHostException("无法解析远程文件主机地址: " + host);
        }
        for (InetAddress address : addresses) {
            if (isNonPublicAddress(address)) {
                log.warn("拦截指向非公网地址的远程拉取连接: host={}, ip={}", host, address.getHostAddress());
                throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID, "禁止访问内网或本地保留地址");
            }
        }
        return addresses;
    }

    static boolean isIpLiteral(String host) {
        String trimmed = host.strip();
        String unwrapped = trimmed.startsWith("[") && trimmed.endsWith("]")
                ? trimmed.substring(1, trimmed.length() - 1)
                : trimmed;
        return InetAddressUtils.isIPv4Address(unwrapped)
                || InetAddressUtils.isIPv6Address(unwrapped)
                || NUMERIC_HOST_PATTERN.matcher(unwrapped).matches();
    }

    static boolean isNonPublicAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address && bytes.length == 4) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            // 100.64.0.0/10 (CGNAT) 与 0.0.0.0/8 保留段
            return first == 0 || (first == 100 && second >= 64 && second <= 127);
        }
        if (address instanceof Inet6Address && bytes.length == 16) {
            // fc00::/7 (IPv6 ULA 私有地址)
            return (bytes[0] & 0xFE) == 0xFC;
        }
        return false;
    }

    /**
     * 按体积上限与整体截止时间分块读取响应流；越界立即取消底层请求释放连接
     */
    static byte[] readBoundedBytes(InputStream in, int maxBytes, long deadlineNanos, Cancellable request)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxBytes, STREAM_BUFFER_SIZE));
        byte[] buffer = new byte[STREAM_BUFFER_SIZE];
        int totalRead = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (System.nanoTime() > deadlineNanos) {
                request.cancel();
                throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
            }
            totalRead += read;
            if (totalRead > maxBytes) {
                request.cancel();
                throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
            }
            out.write(buffer, 0, read);
        }
        if (totalRead == 0) {
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "远程文件内容为空");
        }
        return out.toByteArray();
    }

    private BusinessException findBusinessCause(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof BusinessException businessException) {
                return businessException;
            }
            current = current.getCause();
        }
        return null;
    }

    private boolean isRedirectStatus(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private String extractFilename(URI uri) {
        String path = uri.getPath();
        if (!StringUtils.hasText(path)) {
            return null;
        }
        int slash = path.lastIndexOf('/');
        String candidate = slash >= 0 ? path.substring(slash + 1) : path;
        return StringUtils.hasText(candidate) ? candidate.strip() : null;
    }

    public record RemoteFetchResult(byte[] content, String filename) {
    }

    private record FetchStep(boolean redirect, String location, byte[] content) {
        static FetchStep redirect(String location) {
            return new FetchStep(true, location, null);
        }

        static FetchStep ok(byte[] content) {
            return new FetchStep(false, null, content);
        }
    }
}
