package com.nep.yozora.anime.sync.provider.bangumi;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.constants.SyncRedisConstants;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiCalendarPayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiEpisodePayload;
import com.nep.yozora.anime.sync.provider.bangumi.model.BangumiSubjectPayload;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalAnimeSummary;
import com.nep.yozora.anime.sync.provider.model.ExternalCalendarDay;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodeDetail;
import com.nep.yozora.anime.sync.provider.model.ExternalEpisodePage;
import com.nep.yozora.anime.sync.provider.model.ExternalSearchResult;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;

/**
 * Bangumi 官方公开 API v0 数据源适配器（基于 Apache HttpClient 5 与 Redisson 分布式限流）
 */
@Slf4j
@Component
public class BangumiAnimeSourceProvider implements AnimeSourceProvider {

    private static final int SUBJECT_TYPE_ANIME = 2;
    private static final int EPISODE_PAGE_LIMIT = 100;
    private static final Duration MIN_RATE_LIMIT_KEEP_ALIVE = Duration.ofHours(1);

    private final CloseableHttpClient httpClient;
    private final RestClient restClient;
    private final RedissonClient redissonClient;
    private final String rateLimitKey;
    private final Duration requestInterval;
    private final Duration rateLimitKeepAlive;
    private final Duration rateLimitAcquireTimeout;

    public BangumiAnimeSourceProvider(AnimeSyncProperties properties, RedissonClient redissonClient) {
        AnimeSyncProperties.Bangumi bgm = properties.bangumi();
        Timeout connectTimeout = Timeout.of(bgm.connectTimeout().toMillis(), TimeUnit.MILLISECONDS);
        Timeout readTimeout = Timeout.of(bgm.readTimeout().toMillis(), TimeUnit.MILLISECONDS);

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
        if (bgm.hasProxy()) {
            httpBuilder.setProxy(new HttpHost(bgm.proxyHost().strip(), bgm.proxyPort()));
        }
        this.httpClient = httpBuilder.build();

        RestClient.Builder clientBuilder = RestClient.builder()
                .baseUrl(bgm.baseUrl())
                .requestFactory(new HttpComponentsClientHttpRequestFactory(this.httpClient))
                .defaultHeader(HttpHeaders.USER_AGENT, bgm.userAgent())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
        if (StringUtils.hasText(bgm.accessToken())) {
            clientBuilder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + bgm.accessToken());
        }
        this.restClient = clientBuilder.build();
        this.redissonClient = redissonClient;
        this.requestInterval = properties.requestInterval();
        this.rateLimitKey = SyncRedisConstants.bangumiRateLimitKey(this.requestInterval.toMillis());
        this.rateLimitKeepAlive = this.requestInterval.compareTo(MIN_RATE_LIMIT_KEEP_ALIVE) > 0
                ? this.requestInterval
                : MIN_RATE_LIMIT_KEEP_ALIVE;
        this.rateLimitAcquireTimeout = bgm.readTimeout();
    }

    @PreDestroy
    public void destroy() {
        try {
            httpClient.close();
        } catch (IOException ex) {
            log.warn("关闭 Bangumi HTTP 客户端失败: reason={}", ex.getMessage());
        }
    }

    @Override
    public ExternalSource source() {
        return ExternalSource.BANGUMI;
    }

    @Override
    public String normalizeExternalId(String rawExternalId) {
        return String.valueOf(parseSubjectId(rawExternalId));
    }

    @Override
    public ExternalSearchResult search(String keyword, int page, int size) {
        int offset = Math.max(0, (page - 1) * size);
        Map<String, Object> body = Map.of(
                "keyword", keyword.strip(),
                "filter", Map.of("type", List.of(SUBJECT_TYPE_ANIME)));
        try {
            BangumiSubjectPayload.BangumiSearchResponse response = executeRateLimited(() -> restClient.post()
                    .uri("/v0/search/subjects?limit={limit}&offset={offset}", size, offset)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(BangumiSubjectPayload.BangumiSearchResponse.class));
            if (response == null || response.data() == null) {
                return new ExternalSearchResult(List.of(), 0L);
            }
            List<ExternalAnimeSummary> items = response.data().stream()
                    .filter(item -> item != null && item.id() != null)
                    .map(BangumiFieldMapper::toSummary)
                    .toList();
            long total = response.total() != null ? response.total() : items.size();
            return new ExternalSearchResult(items, total);
        } catch (RestClientResponseException ex) {
            throw mapResponseException("搜索 Bangumi 番剧", ex);
        } catch (RestClientException ex) {
            log.warn("请求 Bangumi 搜索接口网络异常: keyword={}, reason={}", keyword, ex.getMessage());
            throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "访问 Bangumi 搜索接口失败", ex);
        }
    }

    @Override
    public List<ExternalCalendarDay> getCalendar() {
        try {
            List<BangumiCalendarPayload> days = executeRateLimited(() -> restClient.get()
                    .uri("/calendar")
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    }));
            if (days == null || days.isEmpty()) {
                return List.of();
            }
            List<ExternalCalendarDay> result = new ArrayList<>();
            for (BangumiCalendarPayload dayPayload : days) {
                if (dayPayload == null || dayPayload.weekday() == null || dayPayload.weekday().id() == null) {
                    continue;
                }
                int dayId = dayPayload.weekday().id();
                if (dayId < 1 || dayId > 7) {
                    continue;
                }
                DayOfWeek weekday = DayOfWeek.of(dayId);
                List<ExternalAnimeSummary> items = dayPayload.items() == null
                        ? List.of()
                        : dayPayload.items().stream()
                                .filter(item -> item != null && item.id() != null
                                        && (item.type() == null || item.type() == SUBJECT_TYPE_ANIME))
                                .map(item -> BangumiFieldMapper.toCalendarSummary(item, weekday))
                                .toList();
                result.add(new ExternalCalendarDay(weekday, items));
            }
            return result;
        } catch (RestClientResponseException ex) {
            throw mapResponseException("拉取 Bangumi 放送日历", ex);
        } catch (RestClientException ex) {
            log.warn("请求 Bangumi 放送日历网络异常: reason={}", ex.getMessage());
            throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "访问 Bangumi 放送日历失败", ex);
        }
    }

    @Override
    public ExternalAnimeDetail getSubjectDetail(String externalId) {
        long subjectId = parseSubjectId(externalId);
        try {
            BangumiSubjectPayload payload = executeRateLimited(() -> restClient.get()
                    .uri("/v0/subjects/{id}", subjectId)
                    .retrieve()
                    .body(BangumiSubjectPayload.class));
            if (payload == null || payload.id() == null) {
                throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_NOT_FOUND);
            }
            if (payload.type() != null && payload.type() != SUBJECT_TYPE_ANIME) {
                throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_NOT_FOUND, "目标外部条目并非动画类型");
            }
            return BangumiFieldMapper.toDetail(payload);
        } catch (RestClientResponseException ex) {
            throw mapResponseException("拉取 Bangumi 条目详情 subjectId=" + subjectId, ex);
        } catch (RestClientException ex) {
            log.warn("请求 Bangumi 条目详情网络异常: subjectId={}, reason={}", subjectId, ex.getMessage());
            throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "访问 Bangumi 条目详情失败", ex);
        }
    }

    @Override
    public ExternalEpisodePage getEpisodes(String externalId, int startOffset, int maxEpisodes) {
        long subjectId = parseSubjectId(externalId);
        int safeStartOffset = Math.max(0, startOffset);
        int rawBudget = Math.max(1, maxEpisodes);
        List<ExternalEpisodeDetail> collected = new ArrayList<>();
        int offset = safeStartOffset;
        int rawFetched = 0;
        int rawTotal = 0;
        boolean reachedEnd = false;

        while (rawFetched < rawBudget) {
            int pageLimit = Math.min(EPISODE_PAGE_LIMIT, rawBudget - rawFetched);
            try {
                int currentOffset = offset;
                BangumiEpisodePayload.BangumiEpisodePageResponse page = executeRateLimited(() -> restClient.get()
                        .uri("/v0/episodes?subject_id={subjectId}&limit={limit}&offset={offset}",
                                subjectId, pageLimit, currentOffset)
                        .retrieve()
                        .body(BangumiEpisodePayload.BangumiEpisodePageResponse.class));
                if (page == null || page.data() == null || page.data().isEmpty()) {
                    reachedEnd = true;
                    break;
                }
                if (page.total() != null && page.total() > 0) {
                    rawTotal = page.total();
                }
                for (BangumiEpisodePayload item : page.data()) {
                    ExternalEpisodeDetail mapped = BangumiFieldMapper.toEpisode(item);
                    if (mapped != null) {
                        collected.add(mapped);
                    }
                }
                int pageSize = page.data().size();
                offset += pageSize;
                rawFetched += pageSize;
                if (pageSize < pageLimit || (rawTotal > 0 && offset >= rawTotal)) {
                    reachedEnd = true;
                    break;
                }
            } catch (RestClientResponseException ex) {
                throw mapResponseException("拉取 Bangumi 分集列表 subjectId=" + subjectId, ex);
            } catch (RestClientException ex) {
                log.warn("请求 Bangumi 分集列表网络异常: subjectId={}, reason={}", subjectId, ex.getMessage());
                throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "访问 Bangumi 分集列表失败", ex);
            }
        }
        return new ExternalEpisodePage(List.copyOf(collected), safeStartOffset, offset, rawTotal, reachedEnd);
    }

    @Override
    public BroadcastStatus resolveBroadcastStatus(
            ExternalAnimeDetail detail,
            ExternalEpisodePage episodePage,
            BroadcastStatus existingStatus) {
        return BangumiFieldMapper.deriveBroadcastStatus(
                detail.releaseDate(),
                detail.totalEpisodes(),
                episodePage,
                existingStatus);
    }

    private <T> T executeRateLimited(Supplier<T> call) {
        if (!acquireRateLimitPermit()) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "外部数据源请求过于频繁，请稍后重试");
        }
        return call.get();
    }

    private boolean acquireRateLimitPermit() {
        RRateLimiter limiter = redissonClient.getRateLimiter(rateLimitKey);
        try {
            limiter.trySetRate(RateType.OVERALL, 1, requestInterval, rateLimitKeepAlive);
            return limiter.tryAcquire(1, rateLimitAcquireTimeout);
        } catch (RedisException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("not initialized")) {
                try {
                    limiter.trySetRate(RateType.OVERALL, 1, requestInterval, rateLimitKeepAlive);
                    return limiter.tryAcquire(1, rateLimitAcquireTimeout);
                } catch (RedisException retryEx) {
                    log.warn("Bangumi 分布式限流重试失败: key={}, reason={}", rateLimitKey, retryEx.getMessage());
                    throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE,
                            "外部数据源限流服务暂不可用，请稍后重试", retryEx);
                }
            }
            log.warn("Bangumi 分布式限流执行异常: key={}, reason={}", rateLimitKey, ex.getMessage());
            throw new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE,
                    "外部数据源限流服务暂不可用，请稍后重试", ex);
        }
    }

    private long parseSubjectId(String externalId) {
        if (!StringUtils.hasText(externalId)) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "外部条目 ID 不能为空");
        }
        try {
            long id = Long.parseLong(externalId.strip());
            if (id <= 0) {
                throw new BusinessException(ApiCode.BAD_REQUEST, "Bangumi 条目 ID 必须为正整数");
            }
            return id;
        } catch (NumberFormatException ex) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "Bangumi 条目 ID 必须为正整数");
        }
    }

    private BusinessException mapResponseException(String action, RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        if (status == HttpStatus.NOT_FOUND.value()) {
            return new BusinessException(AnimeApiCode.EXTERNAL_ANIME_NOT_FOUND);
        }
        log.warn("{}失败: status={}, body={}", action, status, ex.getResponseBodyAsString());
        if (status == HttpStatus.TOO_MANY_REQUESTS.value()) {
            return new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE, "外部数据源触发限流，请稍后重试", ex);
        }
        return new BusinessException(AnimeApiCode.EXTERNAL_SOURCE_UNAVAILABLE,
                "外部数据源返回异常状态码 " + status, ex);
    }
}
