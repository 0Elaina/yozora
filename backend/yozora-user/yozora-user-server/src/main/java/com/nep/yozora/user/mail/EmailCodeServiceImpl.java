package com.nep.yozora.user.mail;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.List;

import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.utils.EmailUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailCodeServiceImpl implements EmailCodeService {
    private static final RedisScript<Long> CONSUME_CODE_SCRIPT = RedisScript.of("""
            local raw = redis.call('GET', KEYS[1])
            if not raw then
                return -1
            end
            local sep1 = string.find(raw, ':', 1, true)
            if not sep1 then
                redis.call('DEL', KEYS[1])
                return -1
            end
            local sep2 = string.find(raw, ':', sep1 + 1, true)
            local storedHash = string.sub(raw, 1, sep1 - 1)
            local remainingStr
            local storedBound = ''
            if sep2 then
                remainingStr = string.sub(raw, sep1 + 1, sep2 - 1)
                storedBound = string.sub(raw, sep2 + 1)
            else
                remainingStr = string.sub(raw, sep1 + 1)
            end
            local remaining = tonumber(remainingStr) or 0
            if storedHash == ARGV[1] and storedBound == ARGV[2] then
                redis.call('DEL', KEYS[1])
                return 1
            end
            remaining = remaining - 1
            if remaining <= 0 then
                redis.call('DEL', KEYS[1])
            else
                redis.call('SET', KEYS[1], storedHash .. ':' .. tostring(remaining) .. ':' .. storedBound, 'KEEPTTL')
            end
            return 0
            """, Long.class);

    private static final RedisScript<Long> CONSUME_PAIR_SCRIPT = RedisScript.of("""
            local function check_key(key, expected_hash, expected_bound)
                local raw = redis.call('GET', key)
                if not raw then
                    return false, nil, nil, nil
                end
                local sep1 = string.find(raw, ':', 1, true)
                if not sep1 then
                    redis.call('DEL', key)
                    return false, nil, nil, nil
                end
                local sep2 = string.find(raw, ':', sep1 + 1, true)
                local stored_hash = string.sub(raw, 1, sep1 - 1)
                local remaining_str
                local stored_bound = ''
                if sep2 then
                    remaining_str = string.sub(raw, sep1 + 1, sep2 - 1)
                    stored_bound = string.sub(raw, sep2 + 1)
                else
                    remaining_str = string.sub(raw, sep1 + 1)
                end
                local remaining = tonumber(remaining_str) or 0
                if stored_hash == expected_hash and stored_bound == expected_bound then
                    return true, stored_hash, remaining, stored_bound
                end
                return false, stored_hash, remaining, stored_bound
            end
            local function penalize(key, stored_hash, remaining, stored_bound)
                if not stored_hash then
                    return
                end
                local next_remaining = remaining - 1
                if next_remaining <= 0 then
                    redis.call('DEL', key)
                else
                    redis.call('SET', key, stored_hash .. ':' .. tostring(next_remaining) .. ':' .. stored_bound, 'KEEPTTL')
                end
            end
            local ok1, h1, r1, b1 = check_key(KEYS[1], ARGV[1], ARGV[3])
            local ok2, h2, r2, b2 = check_key(KEYS[2], ARGV[2], ARGV[3])
            if ok1 and ok2 then
                redis.call('DEL', KEYS[1], KEYS[2])
                return 3
            end
            if not ok1 then
                penalize(KEYS[1], h1, r1, b1)
            end
            if not ok2 then
                penalize(KEYS[2], h2, r2, b2)
            end
            return (ok1 and 1 or 0) + (ok2 and 2 or 0)
            """, Long.class);

    private final RedisHelper redisHelper;
    private final AuthProperties authProperties;
    private final EmailMailSender emailMailSender;

    @Override
    public void enforceCooldown(String rawEmail, EmailCodePurpose purpose) {
        String email = EmailUtils.normalize(rawEmail);
        String cooldownKey = UserRedisConstants.emailCodeCooldownKey(purpose, email);
        if (!redisHelper.setIfAbsent(cooldownKey, "1", authProperties.emailCode().cooldown())) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_TOO_FREQUENT);
        }
    }

    @Override
    public void sendCode(String rawEmail, EmailCodePurpose purpose, Long boundAccountId) {
        String email = EmailUtils.normalize(rawEmail);
        Long keyOwnerId = resolveKeyOwnerId(purpose, boundAccountId);
        AuthProperties.EmailCode props = authProperties.emailCode();

        String cooldownKey = UserRedisConstants.emailCodeCooldownKey(purpose, email);
        if (!redisHelper.setIfAbsent(cooldownKey, "1", props.cooldown())) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_TOO_FREQUENT);
        }

        OffsetDateTime now = TimeUtils.utcNow();
        String dailyKey = UserRedisConstants.emailCodeDailyKey(email, now.toLocalDate());
        Duration dailyTtl = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC))
                .plusMinutes(5);
        long dailyCount = redisHelper.increment(dailyKey, 1L, dailyTtl);
        if (dailyCount > props.dailyLimitPerEmail()) {
            rollbackCounterAndCooldown(dailyKey, cooldownKey, purpose, boundAccountId);
            throw new BusinessException(UserApiCode.EMAIL_CODE_DAILY_LIMIT);
        }

        String code = EmailUtils.generateVerificationCode();
        String codeKey = UserRedisConstants.emailCodeKey(purpose, email, keyOwnerId);
        String boundTag = boundAccountId != null ? String.valueOf(boundAccountId) : "";
        String payload = sha256Hex(code) + ":" + props.maxVerifyAttempts() + ":" + boundTag;
        redisHelper.template().opsForValue().set(codeKey, payload, props.codeTtl());

        try {
            emailMailSender.sendVerificationCode(email, purpose, code, props.codeTtl());
        } catch (RuntimeException ex) {
            redisHelper.delete(codeKey);
            rollbackCounterAndCooldown(dailyKey, cooldownKey, purpose, boundAccountId);
            throw ex;
        }

        log.info("邮箱验证码发送成功: accountId={}, recipient={}, purpose={}",
                boundAccountId, EmailUtils.mask(email), purpose);
    }

    @Override
    public void verifyAndConsume(String rawEmail, EmailCodePurpose purpose, String inputCode, Long boundAccountId) {
        if (!StringUtils.hasText(inputCode)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
        }
        String email = EmailUtils.normalize(rawEmail);
        Long keyOwnerId = resolveKeyOwnerId(purpose, boundAccountId);
        String codeKey = UserRedisConstants.emailCodeKey(purpose, email, keyOwnerId);
        String expectedBound = boundAccountId != null ? String.valueOf(boundAccountId) : "";
        Long result = redisHelper.template().execute(
                CONSUME_CODE_SCRIPT,
                List.of(codeKey),
                sha256Hex(inputCode.strip()),
                expectedBound);
        if (!Long.valueOf(1L).equals(result)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
        }
    }

    @Override
    public void verifyAndConsumePair(
            String firstEmail,
            EmailCodePurpose firstPurpose,
            String firstCode,
            String firstInvalidMessage,
            String secondEmail,
            EmailCodePurpose secondPurpose,
            String secondCode,
            String secondInvalidMessage,
            Long boundAccountId) {
        if (!StringUtils.hasText(firstCode)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, firstInvalidMessage);
        }
        if (!StringUtils.hasText(secondCode)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, secondInvalidMessage);
        }
        String normalizedFirst = EmailUtils.normalize(firstEmail);
        String normalizedSecond = EmailUtils.normalize(secondEmail);
        String firstKey = UserRedisConstants.emailCodeKey(
                firstPurpose, normalizedFirst, resolveKeyOwnerId(firstPurpose, boundAccountId));
        String secondKey = UserRedisConstants.emailCodeKey(
                secondPurpose, normalizedSecond, resolveKeyOwnerId(secondPurpose, boundAccountId));
        String expectedBound = boundAccountId != null ? String.valueOf(boundAccountId) : "";

        Long result = redisHelper.template().execute(
                CONSUME_PAIR_SCRIPT,
                List.of(firstKey, secondKey),
                sha256Hex(firstCode.strip()),
                sha256Hex(secondCode.strip()),
                expectedBound);
        if (Long.valueOf(3L).equals(result)) {
            return;
        }
        if (Long.valueOf(1L).equals(result)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, secondInvalidMessage);
        }
        if (Long.valueOf(2L).equals(result)) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, firstInvalidMessage);
        }
        throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, firstInvalidMessage + "，且" + secondInvalidMessage);
    }

    private Long resolveKeyOwnerId(EmailCodePurpose purpose, Long boundAccountId) {
        if (!purpose.isPublicPurpose()) {
            if (boundAccountId == null) {
                throw new IllegalArgumentException("非公开邮箱验证码必须绑定发起账号 ID");
            }
            return boundAccountId;
        }
        return null;
    }

    private void rollbackCounterAndCooldown(
            String dailyKey, String cooldownKey, EmailCodePurpose purpose, Long accountId) {
        try {
            redisHelper.delete(cooldownKey);
            redisHelper.template().opsForValue().decrement(dailyKey);
        } catch (RuntimeException ex) {
            log.warn("回滚邮箱验证码频控状态失败: accountId={}, purpose={}", accountId, purpose, ex);
        }
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("缺少 SHA-256 算法支持", ex);
        }
    }
}
