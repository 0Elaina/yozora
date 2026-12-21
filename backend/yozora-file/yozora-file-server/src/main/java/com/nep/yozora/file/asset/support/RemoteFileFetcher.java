package com.nep.yozora.file.asset.support;

import java.io.IOException;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ProxySelector;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.config.properties.FileRemoteImportProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * 远程文件安全拉取器
 * 执行协议与域名白名单校验、禁止字面量 IP、直连内网 IP 防 SSRF 检查、受控重定向与全响应体超时有界读取
 */
@Slf4j
@Component
public class RemoteFileFetcher {

    private static final Pattern IPV4_LITERAL_PATTERN = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern DECIMAL_OR_HEX_HOST_PATTERN = Pattern.compile("^(0x[0-9a-f]+|\\d+)$", Pattern.CASE_INSENSITIVE);

    private final FileRemoteImportProperties properties;
    private final HttpClient httpClient;

    public RemoteFileFetcher(FileRemoteImportProperties properties) {
        this.properties = properties;
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(properties.connectTimeout())
                .followRedirects(HttpClient.Redirect.NEVER);
        if (properties.hasProxy()) {
            builder.proxy(ProxySelector.of(
                    new InetSocketAddress(properties.proxyHost().strip(), properties.proxyPort())));
        }
        this.httpClient = builder.build();
    }

    /**
     * 安全拉取远程文件字节内容（HttpRequest.timeout 完整覆盖请求发送与响应体读取全过程）
     *
     * @param rawUrl 远程文件地址
     * @return 下载结果（字节内容与最终路径提取的文件名）
     */
    public RemoteFetchResult fetch(String rawUrl) {
        URI currentUri = parseAndValidateUri(rawUrl);
        long maxBytes = properties.maxSize().toBytes();

        for (int redirectCount = 0; redirectCount <= properties.maxRedirects(); redirectCount++) {
            HttpRequest request = HttpRequest.newBuilder(currentUri)
                    .timeout(properties.readTimeout())
                    .header(HttpHeaders.USER_AGENT, properties.userAgent())
                    .GET()
                    .build();

            HttpResponse<byte[]> response;
            try {
                response = httpClient.send(request, info -> selectBodySubscriber(info, maxBytes));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件被中断");
            } catch (HttpTimeoutException ex) {
                log.warn("拉取远程文件超时: url={}, timeout={}", currentUri, properties.readTimeout());
                throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件超时");
            } catch (IOException ex) {
                BusinessException businessCause = findBusinessCause(ex);
                if (businessCause != null) {
                    throw businessCause;
                }
                log.warn("请求远程文件网络异常: url={}, reason={}", currentUri, ex.getMessage());
                throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "拉取远程文件网络异常");
            }

            int status = response.statusCode();
            if (isRedirectStatus(status)) {
                if (redirectCount >= properties.maxRedirects()) {
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向次数过多");
                }
                Optional<String> location = response.headers().firstValue(HttpHeaders.LOCATION);
                if (location.isEmpty() || !StringUtils.hasText(location.get())) {
                    throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向缺少目标地址");
                }
                URI resolved = currentUri.resolve(location.get().strip());
                currentUri = parseAndValidateUri(resolved.toString());
                continue;
            }

            if (status < 200 || status >= 300) {
                log.warn("拉取远程文件返回非成功状态: url={}, status={}", currentUri, status);
                throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED,
                        "拉取远程文件失败，远端返回状态码 " + status);
            }

            byte[] content = response.body();
            if (content == null || content.length == 0) {
                throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "远程文件内容为空");
            }
            return new RemoteFetchResult(content, extractFilename(currentUri));
        }

        throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "远程文件重定向次数过多");
    }

    /**
     * 解析并校验远程地址合法性（协议、无内嵌凭证、禁止字面量 IP、域名白名单及直连公网 IP 校验）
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
        if (!properties.hasProxy()) {
            verifyPublicHost(host);
        }
        return uri;
    }

    static boolean isIpLiteral(String host) {
        String trimmed = host.strip();
        if (trimmed.startsWith("[") || trimmed.contains(":")) {
            return true;
        }
        return IPV4_LITERAL_PATTERN.matcher(trimmed).matches()
                || DECIMAL_OR_HEX_HOST_PATTERN.matcher(trimmed).matches();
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

    private HttpResponse.BodySubscriber<byte[]> selectBodySubscriber(HttpResponse.ResponseInfo info, long maxBytes) {
        int status = info.statusCode();
        if (status < 200 || status >= 300) {
            return HttpResponse.BodySubscribers.replacing(new byte[0]);
        }
        OptionalLong declaredLength = info.headers().firstValueAsLong(HttpHeaders.CONTENT_LENGTH);
        if (declaredLength.isPresent() && declaredLength.getAsLong() > maxBytes) {
            return HttpResponse.BodySubscribers.mapping(
                    HttpResponse.BodySubscribers.discarding(),
                    ignored -> {
                        throw new BusinessException(FileApiCode.FILE_SIZE_EXCEEDED);
                    });
        }
        return new BoundedBytesBodySubscriber(maxBytes);
    }

    private void verifyPublicHost(String host) {
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "无法解析远程文件主机地址");
        }
        if (addresses.length == 0) {
            throw new BusinessException(FileApiCode.FILE_REMOTE_FETCH_FAILED, "无法解析远程文件主机地址");
        }
        for (InetAddress address : addresses) {
            if (isNonPublicAddress(address)) {
                log.warn("拦截指向非公网地址的远程拉取请求: host={}, ip={}", host, address.getHostAddress());
                throw new BusinessException(FileApiCode.FILE_REMOTE_URL_INVALID, "禁止访问内网或本地保留地址");
            }
        }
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
}
