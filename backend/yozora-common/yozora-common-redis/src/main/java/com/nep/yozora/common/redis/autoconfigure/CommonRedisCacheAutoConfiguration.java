package com.nep.yozora.common.redis.autoconfigure;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration;
import org.springframework.boot.cache.autoconfigure.CacheProperties;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.redis.properties.YozoraCacheProperties;

import lombok.extern.slf4j.Slf4j;

/**
 * Redis 缓存自动配置类
 * 提供默认的序列化方式、过期时间、Key 前缀策略及按缓存名自定义 TTL 的能力
 */
@Slf4j
@AutoConfiguration(after = DataRedisAutoConfiguration.class, before = CacheAutoConfiguration.class)
@EnableCaching
@ConditionalOnClass({ CacheManager.class, RedisCacheManager.class })
@ConditionalOnBean(RedisConnectionFactory.class)
@ConditionalOnProperty(prefix = "spring.cache", name = "type", havingValue = "redis", matchIfMissing = true)
@EnableConfigurationProperties({ CacheProperties.class, YozoraCacheProperties.class })
public class CommonRedisCacheAutoConfiguration {

    /** 默认缓存 Key 前缀 */
    private static final String DEFAULT_KEY_PREFIX = "yozora:cache:";

    /** 默认缓存过期时间 */
    private static final Duration DEFAULT_TTL = Duration.ofMinutes(30L);

    /**
     * 构建默认 Redis 缓存配置
     *
     * @param cacheProperties Spring 缓存配置属性
     * @return 默认的 Redis 缓存配置实例
     */
    @Bean
    @ConditionalOnMissingBean
    RedisCacheConfiguration yozoraRedisCacheConfiguration(CacheProperties cacheProperties) {
        CacheProperties.Redis redisProperties = cacheProperties.getRedis();
        // 优先使用已配置的正数 TTL，否则回退到默认值
        Duration configuredTtl = redisProperties.getTimeToLive();
        Duration ttl = (configuredTtl != null && configuredTtl.isPositive()) ? configuredTtl : DEFAULT_TTL;

        // 配置 String 键序列化与 JSON 值序列化
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .serializeKeysWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(RedisSerializer.string()))
                .serializeValuesWith(
                        RedisSerializationContext.SerializationPair.fromSerializer(RedisSerializer.json()))
                .entryTtl(ttl);

        // 禁用缓存空值
        if (!redisProperties.isCacheNullValues()) {
            config = config.disableCachingNullValues();
        }

        // 根据开关决定禁用前缀或拼接统一前缀
        if (!redisProperties.isUseKeyPrefix()) {
            config = config.disableKeyPrefix();
        } else {
            String prefix = resolveKeyPrefix(redisProperties.getKeyPrefix());
            config = config.computePrefixWith(
                    cacheName -> prefix + cacheName + ":");
        }

        return config;
    }

    /**
     * 构建 RedisCacheManager 定制器，按缓存名称应用独立的过期时间配置
     *
     * @param defaultCacheConfig    默认 Redis 缓存配置
     * @param yozoraCacheProperties 自定义缓存扩展属性
     * @return RedisCacheManagerBuilder 定制器
     */
    @Bean
    RedisCacheManagerBuilderCustomizer yozoraRedisCacheManagerBuilderCustomizer(
            RedisCacheConfiguration defaultCacheConfig,
            YozoraCacheProperties yozoraCacheProperties) {
        return builder -> {
            Map<String, Duration> ttlMap = yozoraCacheProperties.ttl();
            if (ttlMap.isEmpty()) {
                return;
            }

            Map<String, RedisCacheConfiguration> initialConfigs = new LinkedHashMap<>();

            // 校验并收集有效的缓存名与 TTL 映射
            for (Map.Entry<String, Duration> entry : ttlMap.entrySet()) {
                String cacheName = entry.getKey() == null ? null : entry.getKey().strip();
                if (!StringUtils.hasText(cacheName) || entry.getValue() == null || !entry.getValue().isPositive()) {
                    log.warn("忽略非法的缓存 TTL 配置: cacheName={}, ttl={}", entry.getKey(), entry.getValue());
                    continue;
                }
                initialConfigs.put(
                        cacheName, defaultCacheConfig.entryTtl(entry.getValue()));
            }

            // 注册各缓存空间的初始配置
            if (!initialConfigs.isEmpty()) {
                builder.withInitialCacheConfigurations(initialConfigs);
            }
        };
    }

    /**
     * 解析并规范化缓存 Key 前缀，确保以冒号结尾
     *
     * @param configuredPrefix 配置的原始前缀
     * @return 规范化后的缓存 Key 前缀
     */
    private String resolveKeyPrefix(String configuredPrefix) {
        if (!StringUtils.hasText(configuredPrefix)) {
            return DEFAULT_KEY_PREFIX;
        }
        String normalized = configuredPrefix.strip();
        return normalized.endsWith(":") ? normalized : normalized + ":";
    }
}