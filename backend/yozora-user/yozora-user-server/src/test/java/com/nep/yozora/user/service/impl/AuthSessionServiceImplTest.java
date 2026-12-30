package com.nep.yozora.user.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;
import com.nep.yozora.user.mapper.AuthSessionMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.vo.AuthTokenVO;

@ExtendWith(MockitoExtension.class)
class AuthSessionServiceImplTest {

    @Mock
    private AuthSessionMapper authSessionMapper;
    @Mock
    private JwtTokenCodec jwtTokenCodec;
    @Mock
    private FileUrlResolver fileUrlResolver;
    @Mock
    private RedisHelper redisHelper;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private AuthSessionServiceImpl authSessionService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), AuthSession.class);
    }

    @BeforeEach
    void setUp() {
        AuthProperties properties = new AuthProperties(
                5,
                Duration.ofMinutes(15),
                Duration.ofSeconds(10),
                null,
                null,
                null,
                null);
        authSessionService = new AuthSessionServiceImpl(
                authSessionMapper, jwtTokenCodec, fileUrlResolver, redisHelper, properties);
    }

    @Test
    void requireActiveSessionRejectsRevokedExpiredOrMismatchedSession() {
        JwtRefreshPayload payload = new JwtRefreshPayload(10L, AccountType.USER, 20L, "jti-1");
        AuthSession revoked = buildSession(20L, 10L, AccountType.USER, "jti-1",
                TimeUtils.utcNow().plusDays(1), TimeUtils.utcNow());
        when(authSessionMapper.selectById(20L)).thenReturn(revoked);

        assertThatThrownBy(() -> authSessionService.requireActiveSession(payload, AccountType.USER))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.REFRESH_TOKEN_INVALID);

        AuthSession expired = buildSession(20L, 10L, AccountType.USER, "jti-1",
                TimeUtils.utcNow().minusMinutes(1), null);
        when(authSessionMapper.selectById(20L)).thenReturn(expired);

        assertThatThrownBy(() -> authSessionService.requireActiveSession(payload, AccountType.USER))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.REFRESH_TOKEN_INVALID);
    }

    @Test
    void requireActiveAccessSessionRejectsRevokedOrMissingSession() {
        assertThatThrownBy(() -> authSessionService.requireActiveAccessSession(null, 10L, AccountType.USER))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.UNAUTHORIZED);

        AuthSession revoked = buildSession(20L, 10L, AccountType.USER, "jti-1",
                TimeUtils.utcNow().plusDays(1), TimeUtils.utcNow());
        when(authSessionMapper.selectById(20L)).thenReturn(revoked);

        assertThatThrownBy(() -> authSessionService.requireActiveAccessSession(20L, 10L, AccountType.USER))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.UNAUTHORIZED);

        AuthSession active = buildSession(21L, 10L, AccountType.USER, "jti-2",
                TimeUtils.utcNow().plusDays(1), null);
        when(authSessionMapper.selectById(21L)).thenReturn(active);
        authSessionService.requireActiveAccessSession(21L, 10L, AccountType.USER);
    }

    @Test
    void rotateAllowsConcurrentRetryWithinGraceWindow() {
        AuthSession rotatedSession = buildSession(20L, 10L, AccountType.USER, "jti-new",
                TimeUtils.utcNow().plusDays(7), null);
        UserAccount account = buildUser(10L);
        when(redisHelper.template()).thenReturn(redisTemplate);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(UserRedisConstants.refreshGraceKey("jti-old"))).thenReturn("jti-new");
        when(jwtTokenCodec.issueAccessToken(any(), eq(20L))).thenReturn("access-token");
        when(jwtTokenCodec.issueRefreshToken(eq(10L), eq(AccountType.USER), eq(20L), eq("jti-new"), any()))
                .thenReturn("refresh-token");
        when(jwtTokenCodec.accessExpiresInSeconds()).thenReturn(900L);
        when(jwtTokenCodec.refreshTtl()).thenReturn(Duration.ofDays(7));

        AuthTokenVO result = authSessionService.rotate(
                rotatedSession, "jti-old", account, new ClientMetadata("127.0.0.1", "JUnit"));

        assertThat(result.accessToken()).isEqualTo("access-token");
        assertThat(result.refreshToken()).isEqualTo("refresh-token");
    }

    @Test
    void rotateRevokesSessionOnRefreshTokenReplayOutsideGraceWindow() {
        AuthSession rotatedSession = buildSession(20L, 10L, AccountType.USER, "jti-current",
                TimeUtils.utcNow().plusDays(7), null);
        UserAccount account = buildUser(10L);
        when(redisHelper.template()).thenReturn(redisTemplate);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(UserRedisConstants.refreshGraceKey("jti-stale"))).thenReturn(null);

        assertThatThrownBy(() -> authSessionService.rotate(
                rotatedSession, "jti-stale", account, new ClientMetadata("127.0.0.1", "JUnit")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.REFRESH_TOKEN_INVALID);
        verify(authSessionMapper).update(eq(null), any());
    }

    @Test
    void rotateReplacesJtiAndIssuesNewTokenPair() {
        AuthSession session = buildSession(20L, 10L, AccountType.USER, "jti-old",
                TimeUtils.utcNow().plusDays(3), null);
        UserAccount account = buildUser(10L);
        when(redisHelper.setIfAbsent(eq(UserRedisConstants.refreshGraceKey("jti-old")), any(), eq(Duration.ofSeconds(10))))
                .thenReturn(true);
        when(jwtTokenCodec.refreshTtl()).thenReturn(Duration.ofDays(7));
        when(jwtTokenCodec.accessExpiresInSeconds()).thenReturn(900L);
        when(authSessionMapper.update(eq(null), any())).thenReturn(1);
        when(jwtTokenCodec.issueAccessToken(any(), eq(20L))).thenReturn("new-at");
        when(jwtTokenCodec.issueRefreshToken(eq(10L), eq(AccountType.USER), eq(20L), any(), any()))
                .thenReturn("new-rt");

        AuthTokenVO result = authSessionService.rotate(
                session, "jti-old", account, new ClientMetadata("127.0.0.1", "JUnit"));

        assertThat(result.accessToken()).isEqualTo("new-at");
        assertThat(result.refreshToken()).isEqualTo("new-rt");

        ArgumentCaptor<String> redisJtiCaptor = ArgumentCaptor.forClass(String.class);
        verify(redisHelper).setIfAbsent(
                eq(UserRedisConstants.refreshGraceKey("jti-old")),
                redisJtiCaptor.capture(),
                eq(Duration.ofSeconds(10)));
        String expectedNewJti = redisJtiCaptor.getValue();
        assertThat(expectedNewJti).isNotBlank().isNotEqualTo("jti-old");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<AuthSession>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(authSessionMapper).update(eq(null), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSet()).contains("refresh_jti");
        assertThat(updateCaptor.getValue().getSqlSegment()).contains("refresh_jti", "revoked_at");
        assertThat(updateCaptor.getValue().getParamNameValuePairs().values())
                .contains("jti-old", expectedNewJti);

        ArgumentCaptor<String> issuedJtiCaptor = ArgumentCaptor.forClass(String.class);
        verify(jwtTokenCodec).issueRefreshToken(
                eq(10L), eq(AccountType.USER), eq(20L), issuedJtiCaptor.capture(), any());
        assertThat(issuedJtiCaptor.getValue()).isEqualTo(expectedNewJti);
    }

    private static AuthSession buildSession(
            Long id, Long accountId, AccountType type, String jti, OffsetDateTime expiresAt, OffsetDateTime revokedAt) {
        AuthSession session = new AuthSession();
        session.setId(id);
        session.setAccountId(accountId);
        session.setAccountType(type);
        session.setRefreshJti(jti);
        session.setExpiresAt(expiresAt);
        session.setRevokedAt(revokedAt);
        return session;
    }

    private static UserAccount buildUser(Long id) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setAccountType(AccountType.USER);
        account.setUsername("demo");
        account.setNickname("Demo");
        account.setRole(RoleCode.USER);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }
}
