package com.nep.yozora.user.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.function.Function;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthSessionService;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private UserAccountMapper userAccountMapper;
    @Mock
    private UserProfileMapper userProfileMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private LoginGuardService loginGuardService;
    @Mock
    private JwtTokenCodec jwtTokenCodec;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private FileUrlResolver fileUrlResolver;

    private AuthServiceImpl authService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserAccount.class);
    }

    @BeforeEach
    void setUp() {
        authService = new AuthServiceImpl(
                userAccountMapper,
                userProfileMapper,
                passwordEncoder,
                loginGuardService,
                jwtTokenCodec,
                authSessionService,
                transactionTemplate,
                fileUrlResolver);
    }

    @Test
    void loginRejectsWhenAccountIsLockedByGuard() {
        LoginRequest request = new LoginRequest("demo", "Password123!", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        doThrow(new BusinessException(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED))
                .when(loginGuardService).assertNotLocked(AccountType.USER, "demo", "127.0.0.1");

        assertThatThrownBy(() -> authService.login(request, AccountType.USER, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED);
        verify(userAccountMapper, never()).selectOne(any());
    }

    @Test
    void loginRecordsFailureWhenPasswordDoesNotMatch() {
        UserAccount account = buildAccount(101L, AccountType.USER, AccountStatus.ACTIVE, "encoded-old");
        LoginRequest request = new LoginRequest(" demo ", "WrongPass!", RefreshTokenMode.JSON);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(passwordEncoder.matches("WrongPass!", "encoded-old")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request, AccountType.USER, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.INVALID_CREDENTIALS);
        verify(loginGuardService).recordFailure(AccountType.USER, "demo", "127.0.0.1");
        verify(authSessionService, never()).create(any(), any());
    }

    @Test
    void loginBlocksBannedAccountWithoutCreatingSession() {
        UserAccount account = buildAccount(102L, AccountType.USER, AccountStatus.BANNED, "encoded");
        LoginRequest request = new LoginRequest("demo", "Password123!", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(passwordEncoder.matches("Password123!", "encoded")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(request, AccountType.USER, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.ACCOUNT_BANNED);
        verify(authSessionService, never()).create(any(), any());
    }

    @Test
    void refreshRevokesSessionWhenAccountIsNoLongerActive() {
        JwtRefreshPayload payload = new JwtRefreshPayload(201L, AccountType.USER, 301L, "jti-1");
        AuthSession session = buildSession(301L, 201L, AccountType.USER, "jti-1");
        UserAccount bannedAccount = buildAccount(201L, AccountType.USER, AccountStatus.BANNED, "encoded");
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");

        when(jwtTokenCodec.verifyRefreshToken("rt", AccountType.USER, UserApiCode.REFRESH_TOKEN_INVALID))
                .thenReturn(payload);
        when(authSessionService.requireActiveSession(payload, AccountType.USER)).thenReturn(session);
        when(userAccountMapper.selectById(201L)).thenReturn(bannedAccount);

        assertThatThrownBy(() -> authService.refresh("rt", AccountType.USER, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.ACCOUNT_BANNED);
        verify(authSessionService).revokeSessionById(301L);
        verify(authSessionService, never()).rotate(any(), any(), any(), any());
    }

    @Test
    void refreshRejectsCrossAccountTypeMismatch() {
        JwtRefreshPayload payload = new JwtRefreshPayload(202L, AccountType.ADMIN, 302L, "jti-2");
        AuthSession session = buildSession(302L, 202L, AccountType.ADMIN, "jti-2");
        UserAccount userAccount = buildAccount(202L, AccountType.USER, AccountStatus.ACTIVE, "encoded");
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");

        when(jwtTokenCodec.verifyRefreshToken("rt", AccountType.ADMIN, UserApiCode.REFRESH_TOKEN_INVALID))
                .thenReturn(payload);
        when(authSessionService.requireActiveSession(payload, AccountType.ADMIN)).thenReturn(session);
        when(userAccountMapper.selectById(202L)).thenReturn(userAccount);

        assertThatThrownBy(() -> authService.refresh("rt", AccountType.ADMIN, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.REFRESH_TOKEN_INVALID);
        verify(authSessionService, never()).rotate(any(), any(), any(), any());
    }

    @Test
    void loginCreatesSessionAndClearsFailureGuardOnSuccess() {
        UserAccount account = buildAccount(103L, AccountType.ADMIN, AccountStatus.ACTIVE, "encoded");
        LoginRequest request = new LoginRequest("admin", "Admin@123456", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        AuthTokenVO expectedToken = AuthTokenVO.builder().accessToken("at").refreshToken("rt").build();

        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(passwordEncoder.matches("Admin@123456", "encoded")).thenReturn(true);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<AuthTokenVO> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);
        when(authSessionService.create(account, client)).thenReturn(expectedToken);

        AuthTokenVO result = authService.login(request, AccountType.ADMIN, client);

        assertThat(result).isSameAs(expectedToken);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<UserAccount>> queryCaptor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(userAccountMapper).selectOne(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("account_type", "username");
        assertThat(queryCaptor.getValue().getParamNameValuePairs().values())
                .contains(AccountType.ADMIN, "admin");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<UserAccount>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userAccountMapper).update(eq(null), updateCaptor.capture());
        LambdaUpdateWrapper<UserAccount> updateWrapper = updateCaptor.getValue();
        assertThat(updateWrapper.getSqlSet()).contains("last_login_at", "updated_at");
        assertThat(updateWrapper.getSqlSegment()).contains("id", "password_hash", "status");
        assertThat(updateWrapper.getParamNameValuePairs().values())
                .contains(103L, "encoded", AccountStatus.ACTIVE);
        verify(loginGuardService).clearFailures(AccountType.ADMIN, "admin", "127.0.0.1");
    }

    @Test
    void loginRejectsWithoutCreatingSessionWhenBannedConcurrentlyBeforeUpdate() {
        UserAccount activeBeforeTx = buildAccount(104L, AccountType.USER, AccountStatus.ACTIVE, "encoded");
        UserAccount bannedInTx = buildAccount(104L, AccountType.USER, AccountStatus.BANNED, "encoded");
        LoginRequest request = new LoginRequest("demo", "User@123456", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");

        when(userAccountMapper.selectOne(any())).thenReturn(activeBeforeTx);
        when(passwordEncoder.matches("User@123456", "encoded")).thenReturn(true);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<AuthTokenVO> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(userAccountMapper.update(eq(null), any())).thenReturn(0);
        when(userAccountMapper.selectById(104L)).thenReturn(bannedInTx);

        assertThatThrownBy(() -> authService.login(request, AccountType.USER, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.ACCOUNT_BANNED);
        verify(authSessionService, never()).create(any(), any());
        verify(loginGuardService, never()).clearFailures(any(), any(), any());
    }

    @Test
    void changePasswordUpdatesHashAndRevokesAllActiveSessions() {
        UserAccount admin = buildAccount(1L, AccountType.ADMIN, AccountStatus.ACTIVE, "old-hash");
        ChangePasswordRequest request = new ChangePasswordRequest("OldPass1!", "NewPass2!");
        when(userAccountMapper.selectById(1L)).thenReturn(admin);
        when(passwordEncoder.matches("OldPass1!", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass2!")).thenReturn("new-hash");
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);

        authService.changePassword(1L, AccountType.ADMIN, request);

        verify(authSessionService).revokeAllActiveSessions(1L, AccountType.ADMIN);
    }

    @Test
    void changePasswordRejectsWhenUnchangedOrCurrentPasswordInvalid() {
        UserAccount admin = buildAccount(1L, AccountType.ADMIN, AccountStatus.ACTIVE, "old-hash");
        when(userAccountMapper.selectById(1L)).thenReturn(admin);
        when(passwordEncoder.matches("SamePass1!", "old-hash")).thenReturn(true);

        assertThatThrownBy(() -> authService.changePassword(
                1L, AccountType.ADMIN, new ChangePasswordRequest("SamePass1!", "SamePass1!")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.PASSWORD_UNCHANGED);
        verify(authSessionService, never()).revokeAllActiveSessions(any(Long.class), any());
    }

    private static UserAccount buildAccount(Long id, AccountType type, AccountStatus status, String hash) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setAccountType(type);
        account.setUsername("user_" + id);
        account.setNickname("User " + id);
        account.setPasswordHash(hash);
        account.setRole(type == AccountType.ADMIN ? RoleCode.SUPER_ADMIN : RoleCode.USER);
        account.setStatus(status);
        return account;
    }

    private static AuthSession buildSession(Long id, Long accountId, AccountType type, String jti) {
        AuthSession session = new AuthSession();
        session.setId(id);
        session.setAccountId(accountId);
        session.setAccountType(type);
        session.setRefreshJti(jti);
        session.setExpiresAt(TimeUtils.utcNow().plusDays(7));
        return session;
    }
}
