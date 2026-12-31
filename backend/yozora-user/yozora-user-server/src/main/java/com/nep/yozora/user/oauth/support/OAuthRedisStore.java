package com.nep.yozora.user.oauth.support;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;
import com.nep.yozora.user.oauth.model.OAuthStatePayload;
import com.nep.yozora.user.oauth.model.OAuthTicketPayload;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * OAuth state 与一次性换票 ticket 的 Redis 原子存取组件（使用 GETDEL 防重放）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OAuthRedisStore {
    private final RedisHelper redisHelper;
    private final JsonMapper jsonMapper;
    private final OAuthProperties properties;

    public void saveState(String state, OAuthStatePayload payload) {
        redisHelper.setJson(UserRedisConstants.oauthStateKey(state), payload, properties.stateTtl());
    }

    public Optional<OAuthStatePayload> consumeState(String state) {
        if (!StringUtils.hasText(state)) {
            return Optional.empty();
        }
        return getAndDeleteJson(UserRedisConstants.oauthStateKey(state), OAuthStatePayload.class);
    }

    public void saveTicket(String ticket, OAuthTicketPayload payload) {
        redisHelper.setJson(UserRedisConstants.oauthTicketKey(ticket), payload, properties.ticketTtl());
    }

    public Optional<OAuthTicketPayload> consumeTicket(String ticket) {
        if (!StringUtils.hasText(ticket)) {
            return Optional.empty();
        }
        return getAndDeleteJson(UserRedisConstants.oauthTicketKey(ticket), OAuthTicketPayload.class);
    }

    private <T> Optional<T> getAndDeleteJson(String key, Class<T> type) {
        String raw = redisHelper.template().opsForValue().getAndDelete(key);
        if (!StringUtils.hasText(raw)) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(jsonMapper.readValue(raw, type));
        } catch (JacksonException ex) {
            log.warn("OAuth Redis 载荷反序列化失败: key={}", key, ex);
            return Optional.empty();
        }
    }
}
