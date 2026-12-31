package com.nep.yozora.user.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.model.enums.EmailCodePurpose;

@ExtendWith(MockitoExtension.class)
class EmailCodeServiceImplTest {

    @Mock
    private RedisHelper redisHelper;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private EmailMailSender emailMailSender;

    private EmailCodeServiceImpl emailCodeService;

    @BeforeEach
    void setUp() {
        AuthProperties authProperties = new AuthProperties(
                5,
                Duration.ofMinutes(15),
                Duration.ofSeconds(10),
                null,
                null,
                null,
                new AuthProperties.EmailCode(
                        Duration.ofMinutes(5),
                        Duration.ofSeconds(60),
                        5,
                        15,
                        "noreply@yozora.dev",
                        "Yozora"));
        emailCodeService = new EmailCodeServiceImpl(redisHelper, authProperties, emailMailSender);
    }

    @Test
    void sendCodeRejectsDuringCooldown() {
        when(redisHelper.setIfAbsent(anyString(), eq("1"), eq(Duration.ofSeconds(60)))).thenReturn(false);

        assertThatThrownBy(() -> emailCodeService.sendCode("Test@Example.com", EmailCodePurpose.REGISTER, null))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_CODE_TOO_FREQUENT);
        verify(emailMailSender, never()).sendVerificationCode(anyString(), any(), anyString(), any());
    }

    @Test
    void sendCodeRejectsAndRollsBackWhenDailyLimitExceeded() {
        when(redisHelper.setIfAbsent(anyString(), eq("1"), eq(Duration.ofSeconds(60)))).thenReturn(true);
        when(redisHelper.increment(anyString(), eq(1L), any(Duration.class))).thenReturn(16L);
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        assertThatThrownBy(() -> emailCodeService.sendCode("Test@Example.com", EmailCodePurpose.REGISTER, null))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_CODE_DAILY_LIMIT);
        verify(redisHelper).delete(anyString());
        verify(valueOperations).decrement(anyString());
        verify(emailMailSender, never()).sendVerificationCode(anyString(), any(), anyString(), any());
    }

    @Test
    void sendCodeStoresHashedPayloadWithBoundAccountAndRollsBackOnMailFailure() {
        when(redisHelper.setIfAbsent(anyString(), eq("1"), eq(Duration.ofSeconds(60)))).thenReturn(true);
        when(redisHelper.increment(anyString(), eq(1L), any(Duration.class))).thenReturn(1L);
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        doThrow(new BusinessException(UserApiCode.EMAIL_SEND_FAILED))
                .when(emailMailSender).sendVerificationCode(eq("test@example.com"), eq(EmailCodePurpose.LOGIN), anyString(), eq(Duration.ofMinutes(5)));

        assertThatThrownBy(() -> emailCodeService.sendCode(" Test@Example.com ", EmailCodePurpose.LOGIN, 1001L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_SEND_FAILED);

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailMailSender).sendVerificationCode(eq("test@example.com"), eq(EmailCodePurpose.LOGIN), codeCaptor.capture(), eq(Duration.ofMinutes(5)));
        assertThat(codeCaptor.getValue()).matches("^\\d{6}$");
        verify(valueOperations).set(
                eq("yozora:user:email-code:login:test@example.com"),
                eq(EmailCodeServiceImpl.sha256Hex(codeCaptor.getValue()) + ":5:1001"),
                eq(Duration.ofMinutes(5)));
        verify(redisHelper).delete("yozora:user:email-code:login:test@example.com");
        verify(redisHelper).delete("yozora:user:email-code-cooldown:login:test@example.com");
        verify(valueOperations).decrement(anyString());
    }

    @Test
    void sendBindEmailCodeScopesCodeKeyByOwnerUserIdAndSharesCooldownByEmail() {
        when(redisHelper.setIfAbsent(eq("yozora:user:email-code-cooldown:bind_email:new@example.com"), eq("1"), eq(Duration.ofSeconds(60))))
                .thenReturn(true);
        when(redisHelper.increment(anyString(), eq(1L), any(Duration.class))).thenReturn(1L);
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        emailCodeService.sendCode("New@Example.com", EmailCodePurpose.BIND_EMAIL, 88L);

        verify(valueOperations).set(
                eq("yozora:user:email-code:bind_email:88:new@example.com"),
                anyString(),
                eq(Duration.ofMinutes(5)));
    }

    @Test
    @SuppressWarnings("unchecked")
    void verifyAndConsumeMatchesHashAndBoundAccountId() {
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        when(stringRedisTemplate.execute(
                any(RedisScript.class),
                eq(List.of("yozora:user:email-code:bind_email:88:test@example.com")),
                eq(EmailCodeServiceImpl.sha256Hex("123456")),
                eq("88")))
                .thenReturn(1L);

        emailCodeService.verifyAndConsume("Test@Example.com", EmailCodePurpose.BIND_EMAIL, " 123456 ", 88L);

        when(stringRedisTemplate.execute(
                any(RedisScript.class),
                anyList(),
                eq(EmailCodeServiceImpl.sha256Hex("000000")),
                eq("88")))
                .thenReturn(0L);

        assertThatThrownBy(() -> emailCodeService.verifyAndConsume("Test@Example.com", EmailCodePurpose.BIND_EMAIL, "000000", 88L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_CODE_INVALID);
    }

    @Test
    @SuppressWarnings("unchecked")
    void verifyAndConsumePairAtomicallyConsumesBothOrReportsExactInvalidCode() {
        when(redisHelper.template()).thenReturn(stringRedisTemplate);
        List<String> expectedKeys = List.of(
                "yozora:user:email-code:verify_identity:88:old@example.com",
                "yozora:user:email-code:bind_email:88:new@example.com");

        when(stringRedisTemplate.execute(
                any(RedisScript.class),
                eq(expectedKeys),
                eq(EmailCodeServiceImpl.sha256Hex("111222")),
                eq(EmailCodeServiceImpl.sha256Hex("654321")),
                eq("88")))
                .thenReturn(3L);
        emailCodeService.verifyAndConsumePair(
                "Old@Example.com", EmailCodePurpose.VERIFY_IDENTITY, "111222", "当前邮箱安全验证码错误或已过期",
                "New@Example.com", EmailCodePurpose.BIND_EMAIL, "654321", "新邮箱验证码错误或已过期",
                88L);

        when(stringRedisTemplate.execute(
                any(RedisScript.class),
                eq(expectedKeys),
                eq(EmailCodeServiceImpl.sha256Hex("111222")),
                eq(EmailCodeServiceImpl.sha256Hex("000000")),
                eq("88")))
                .thenReturn(1L);
        assertThatThrownBy(() -> emailCodeService.verifyAndConsumePair(
                "old@example.com", EmailCodePurpose.VERIFY_IDENTITY, "111222", "当前邮箱安全验证码错误或已过期",
                "new@example.com", EmailCodePurpose.BIND_EMAIL, "000000", "新邮箱验证码错误或已过期",
                88L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("新邮箱验证码错误或已过期");

        when(stringRedisTemplate.execute(
                any(RedisScript.class),
                eq(expectedKeys),
                eq(EmailCodeServiceImpl.sha256Hex("000000")),
                eq(EmailCodeServiceImpl.sha256Hex("654321")),
                eq("88")))
                .thenReturn(2L);
        assertThatThrownBy(() -> emailCodeService.verifyAndConsumePair(
                "old@example.com", EmailCodePurpose.VERIFY_IDENTITY, "000000", "当前邮箱安全验证码错误或已过期",
                "new@example.com", EmailCodePurpose.BIND_EMAIL, "654321", "新邮箱验证码错误或已过期",
                88L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("当前邮箱安全验证码错误或已过期");
    }
}
