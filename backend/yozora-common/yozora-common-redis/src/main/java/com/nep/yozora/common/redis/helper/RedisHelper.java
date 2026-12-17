package com.nep.yozora.common.redis.helper;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.util.StringUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Redis 操作辅助类，封装 JSON 读写与常用键值操作
 */
@Slf4j
@RequiredArgsConstructor
public class RedisHelper {

    private final StringRedisTemplate stringRedisTemplate;
    private final JsonMapper jsonMapper;

    /**
     * 原子递增指定键的值并在未设置过期时间时补充过期时间的Lua脚本
     */
    private static final RedisScript<Long> INCREMENT_WITH_TTL_SCRIPT = RedisScript.of("""
                -- 按指定步长递增键值
                local v = redis.call('INCRBY', KEYS[1], tonumber(ARGV[1]));
                -- 若键未设置过期时间则补充毫秒级过期时间
                if redis.call('PTTL', KEYS[1]) < 0 then
                    redis.call('PEXPIRE', KEYS[1], tonumber(ARGV[2]))
                end;
                -- 返回递增后的最新值
                return v;
            """, Long.class);

    /**
     * 当指定键的值与目标值一致时原子性删除该键的Lua脚本
     */
    private static final RedisScript<Long> DELETE_IF_EQUALS_SCRIPT = RedisScript.of("""
                -- 比对当前键值与目标值是否一致
                if redis.call('GET', KEYS[1]) == ARGV[1] then
                    -- 一致则删除该键并返回删除数量
                    return redis.call('DEL', KEYS[1])
                else
                    -- 不一致则不删除并返回0
                    return 0
                end
            """, Long.class);

    /**
     * 将对象序列化为 JSON 写入缓存并设置过期时间
     *
     * @param key   缓存键
     * @param value 缓存值
     * @param ttl   过期时间，必须大于 0
     */
    public void setJson(String key, Object value, Duration ttl) {
        requirePositiveTtl(ttl);
        String json = jsonMapper.writeValueAsString(value);
        stringRedisTemplate.opsForValue().set(key, json, ttl);
    }

    /**
     * 读取缓存并按指定类型反序列化
     *
     * @param key  缓存键
     * @param type 目标类型
     * @param <T>  返回值泛型
     * @return 反序列化后的结果，未命中或失败时返回空
     */
    public <T> Optional<T> getJson(String key, Class<T> type) {
        String raw = stringRedisTemplate.opsForValue().get(key);
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }

        try {
            return Optional.ofNullable(jsonMapper.readValue(raw, type));
        } catch (JacksonException ex) {
            // 反序列化异常时清理脏数据，避免持续触发解析失败
            log.warn("Redis 缓存反序列化失败，已自动清理脏键: key={}", key, ex);
            stringRedisTemplate.delete(key);
            return Optional.empty();
        }
    }

    /**
     * 读取缓存并按泛型引用反序列化
     *
     * @param key     缓存键
     * @param typeRef 泛型类型引用
     * @param <T>     返回值泛型
     * @return 反序列化后的结果，未命中或失败时返回空
     */
    public <T> Optional<T> getJson(String key, TypeReference<T> typeRef) {
        String raw = stringRedisTemplate.opsForValue().get(key);
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }

        try {
            return Optional.ofNullable(jsonMapper.readValue(raw, typeRef));
        } catch (JacksonException ex) {
            // 反序列化异常时清理脏数据，避免持续触发解析失败
            log.warn("Redis 缓存反序列化失败，已自动清理脏键: key={}", key, ex);
            stringRedisTemplate.delete(key);
            return Optional.empty();
        }
    }

    /**
     * 从 Redis 获取 JSON 字符串并反序列化为指定元素类型的列表
     *
     * @param key         缓存键
     * @param elementType 列表元素类型
     * @param <T>         列表元素泛型
     * @return 反序列化后的列表，不存在或反序列化失败时返回空 Optional
     */
    public <T> Optional<List<T>> getJsonList(String key, Class<T> elementType) {
        // 读取缓存原始 JSON 字符串，为空时直接返回空 Optional
        String raw = stringRedisTemplate.opsForValue().get(key);
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }

        try {
            // 构造目标列表类型并执行反序列化
            JavaType listType = jsonMapper.getTypeFactory().constructCollectionType(List.class, elementType);
            return Optional.ofNullable(jsonMapper.readValue(raw, listType));
        } catch (JacksonException ex) {
            // 反序列化失败时记录告警并清理脏缓存键
            log.warn("Redis 缓存反序列化失败，已自动清理脏键: key={}", key, ex);
            stringRedisTemplate.delete(key);
            return Optional.empty();
        }
    }

    /**
     * 键不存在时写入值并设置过期时间
     *
     * @param key   缓存键
     * @param value 缓存值
     * @param ttl   过期时间，必须大于 0
     * @return 写入成功返回 true，否则返回 false
     */
    public boolean setIfAbsent(String key, String value, Duration ttl) {
        requirePositiveTtl(ttl);
        return Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(key, value, ttl));
    }

    /**
     * 删除单个缓存键
     *
     * @param key 缓存键
     * @return 删除成功返回 true，否则返回 false
     */
    public boolean delete(String key) {
        return Boolean.TRUE.equals(stringRedisTemplate.delete(key));
    }

    /**
     * 批量删除缓存键
     *
     * @param keys 缓存键集合
     * @return 实际删除的键数量
     */
    public long delete(Collection<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return 0L;
        }
        Long count = stringRedisTemplate.delete(keys);
        return count != null ? count : 0L;
    }

    /**
     * 原子递增计数器并在首次创建时设置过期时间
     *
     * @param key   缓存键
     * @param delta 递增量
     * @param ttl   过期时间，为空或非正数时不设置
     * @return 递增后的当前值
     */
    public long increment(String key, long delta, Duration ttl) {
        Long current;
        // 无有效 TTL 时直接递增，否则通过 Lua 脚本原子设置过期时间
        if (ttl == null || !ttl.isPositive()) {
            current = stringRedisTemplate.opsForValue().increment(key, delta);
        } else {
            current = stringRedisTemplate.execute(
                    INCREMENT_WITH_TTL_SCRIPT,
                    List.of(key),
                    String.valueOf(delta),
                    String.valueOf(ttl.toMillis()));
        }
        return current != null ? current : 0L;
    }

    /**
     * 仅在指定键不存在时将对象序列化为JSON并写入Redis同时设置过期时间
     *
     * @param key   缓存键
     * @param value 待缓存的对象
     * @param ttl   过期时间
     * @return 写入成功返回true，键已存在返回false
     */
    public boolean setJsonIfAbsent(String key, Object value, Duration ttl) {
        // 校验过期时间必须为正数
        requirePositiveTtl(ttl);
        // 将对象序列化为JSON字符串
        String json = jsonMapper.writeValueAsString(value);

        // 键不存在时写入缓存并设置过期时间
        return Boolean.TRUE.equals(
                stringRedisTemplate.opsForValue().setIfAbsent(
                        key, json, ttl));
    }

    /**
     * 当指定键对应的缓存值与目标值一致时原子性删除该键
     *
     * @param key   缓存键
     * @param value 期望匹配的缓存值
     * @return 删除成功返回true，未匹配或键不存在返回false
     */
    public boolean deleteIfEquals(String key, String value) {
        // 目标值为空时直接返回
        if (!StringUtils.hasText(value)) {
            return false;
        }

        // 执行Lua脚本实现比对与删除的原子操作
        Long deleted = stringRedisTemplate.execute(
                DELETE_IF_EQUALS_SCRIPT,
                List.of(key),
                value);
        // 根据脚本返回结果判断是否删除成功
        return deleted != null && deleted > 0L;
    }

    /**
     * 获取底层 StringRedisTemplate 实例
     *
     * @return StringRedisTemplate 实例
     */
    public StringRedisTemplate template() {
        return stringRedisTemplate;
    }

    /**
     * 校验过期时间必须为正数
     *
     * @param ttl 待校验的过期时间
     */
    private void requirePositiveTtl(Duration ttl) {
        if (ttl == null || !ttl.isPositive()) {
            throw new IllegalArgumentException("Redis 过期时间必须大于 0");
        }
    }
}