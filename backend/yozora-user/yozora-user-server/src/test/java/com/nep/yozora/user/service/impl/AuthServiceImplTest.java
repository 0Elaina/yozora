package com.nep.yozora.user.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.mail.EmailCodeService;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.AdminLoginRequest;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.EmailCodeLoginRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.dto.ResetPasswordRequest;
import com.nep.yozora.user.model.dto.SendEmailCodeRequest;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.security.AccountReauthHelper;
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
    private EmailCodeService emailCodeService;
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
        AccountReauthHelper accountReauthHelper =
                new AccountReauthHelper(loginGuardService, passwordEncoder, emailCodeService);
        authService = new AuthServiceImpl(
                userAccountMapper,
                userProfileMapper,
                passwordEncoder,
                loginGuardService,
                accountReauthHelper,
                jwtTokenCodec,
                authSessionService,
                emailCodeService,
                transactionTemplate,
                fileUrlResolver);
    }

    @Test
    void sendPublicEmailCodeEnforcesTieredAntiEnumeration() {
        assertThatThrownBy(() -> authService.sendPublicEmailCode(
                new SendEmailCodeRequest("demo@example.com", EmailCodePurpose.BIND_EMAIL)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.BAD_REQUEST);

        UserAccount existing = buildAccount(10L, AccountType.USER, AccountStatus.ACTIVE, "encoded");
        when(userAccountMapper.selectOne(any())).thenReturn(existing);
        assertThatThrownBy(() -> authService.sendPublicEmailCode(
                new SendEmailCodeRequest("Demo@Example.com", EmailCodePurpose.REGISTER)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_ALREADY_EXISTS);

        // 登录与重置密码对未注册或封禁邮箱静默受理并施加统一冷却，不泄露状态也不发信
        when(userAccountMapper.selectOne(any())).thenReturn(null);
        authService.sendPublicEmailCode(new SendEmailCodeRequest("missing@example.com", EmailCodePurpose.LOGIN));
        UserAccount banned = buildAccount(11L, AccountType.USER, AccountStatus.BANNED, "encoded");
        when(userAccountMapper.selectOne(any())).thenReturn(banned);
        authService.sendPublicEmailCode(new SendEmailCodeRequest("banned@example.com", EmailCodePurpose.RESET_PASSWORD));
        verify(emailCodeService).enforceCooldown("missing@example.com", EmailCodePurpose.LOGIN);
        verify(emailCodeService).enforceCooldown("banned@example.com", EmailCodePurpose.RESET_PASSWORD);
        verify(emailCodeService, never()).sendCode(any(), any(), any());

        // 正常用户签发登录验证码时绑定账号 ID
        when(userAccountMapper.selectOne(any())).thenReturn(existing);
        authService.sendPublicEmailCode(new SendEmailCodeRequest("Demo@Example.com", EmailCodePurpose.LOGIN));
        verify(emailCodeService).sendCode("demo@example.com", EmailCodePurpose.LOGIN, 10L);
    }

    @Test
    void registerUserVerifiesCodeGeneratesUsernameAndRetriesOutsideAbortedTx() {
        RegisterRequest request = new RegisterRequest(
                "Alice@Example.com", "123456", "Password123!", null, RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        AuthTokenVO expected = AuthTokenVO.builder().accessToken("at").refreshToken("rt").build();

        when(userAccountMapper.selectOne(any())).thenReturn(null);
        when(passwordEncoder.encode("Password123!")).thenReturn("encoded-pw");
        stubTransactionExecute();
        // 首次模拟随机用户名冲突回滚，第二次在全新短事务内成功插入
        when(userAccountMapper.insert(any(UserAccount.class)))
                .thenThrow(new DuplicateKeyException("duplicate username"))
                .thenAnswer(inv -> {
                    UserAccount acc = inv.getArgument(0);
                    acc.setId(500L);
                    return 1;
                });
        when(authSessionService.create(any(UserAccount.class), eq(client))).thenReturn(expected);

        AuthTokenVO result = authService.registerUser(request, client);

        assertThat(result).isSameAs(expected);
        verify(emailCodeService).verifyAndConsume("alice@example.com", EmailCodePurpose.REGISTER, "123456", null);
        verify(transactionTemplate, times(2)).execute(any());

        ArgumentCaptor<UserProfile> profileCaptor = ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileMapper).insert(profileCaptor.capture());
        assertThat(profileCaptor.getValue().getUserId()).isEqualTo(500L);
    }

    @Test
    void loginUserRejectsWhenAccountIsLockedByGuard() {
        LoginRequest request = new LoginRequest("demo", "Password123!", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        doThrow(new BusinessException(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED))
                .when(loginGuardService).assertNotLocked(AccountType.USER, "demo", "127.0.0.1");

        assertThatThrownBy(() -> authService.loginUser(request, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.LOGIN_ATTEMPTS_EXCEEDED);
        verify(userAccountMapper, never()).selectOne(any());
    }

    @Test
    void loginUserSupportsEmailAndRejectsPasswordlessAccount() {
        UserAccount passwordless = buildAccount(101L, AccountType.USER, AccountStatus.ACTIVE, null);
        LoginRequest request = new LoginRequest(" Alice@Example.com ", "Password123!", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        when(userAccountMapper.selectOne(any())).thenReturn(passwordless);

        assertThatThrownBy(() -> authService.loginUser(request, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.INVALID_CREDENTIALS);
        verify(loginGuardService).recordFailure(AccountType.USER, "alice@example.com", "127.0.0.1");
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void loginByEmailCodeHidesUnregisteredEmailAndEnforcesBoundAccountAndEmailCondition() {
        EmailCodeLoginRequest request = new EmailCodeLoginRequest(
                "Alice@Example.com", "654321", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");

        when(userAccountMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> authService.loginByEmailCode(request, client))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_CODE_INVALID);
        verify(loginGuardService).recordFailure(AccountType.USER, "alice@example.com", "127.0.0.1");

        UserAccount user = buildAccount(105L, AccountType.USER, AccountStatus.ACTIVE, null);
        user.setEmail("alice@example.com");
        AuthTokenVO expected = AuthTokenVO.builder().accessToken("at").refreshToken("rt").build();
        when(userAccountMapper.selectOne(any())).thenReturn(user);
        stubTransactionExecute();
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);
        when(authSessionService.create(user, client)).thenReturn(expected);

        AuthTokenVO result = authService.loginByEmailCode(request, client);

        assertThat(result).isSameAs(expected);
        verify(emailCodeService).verifyAndConsume("alice@example.com", EmailCodePurpose.LOGIN, "654321", 105L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<UserAccount>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userAccountMapper).update(eq(null), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSegment()).contains("email");
        verify(loginGuardService).clearFailures(AccountType.USER, "alice@example.com", "127.0.0.1");
    }

    @Test
    void loginAdminCreatesSessionAndClearsFailureGuardOnSuccess() {
        UserAccount account = buildAccount(103L, AccountType.ADMIN, AccountStatus.ACTIVE, "encoded");
        AdminLoginRequest request = new AdminLoginRequest("admin", "Admin@123456", RefreshTokenMode.COOKIE);
        ClientMetadata client = new ClientMetadata("127.0.0.1", "JUnit");
        AuthTokenVO expectedToken = AuthTokenVO.builder().accessToken("at").refreshToken("rt").build();

        when(userAccountMapper.selectOne(any())).thenReturn(account);
        when(passwordEncoder.matches("Admin@123456", "encoded")).thenReturn(true);
        stubTransactionExecute();
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);
        when(authSessionService.create(account, client)).thenReturn(expectedToken);

        AuthTokenVO result = authService.loginAdmin(request, client);

        assertThat(result).isSameAs(expectedToken);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<UserAccount>> queryCaptor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(userAccountMapper).selectOne(queryCaptor.capture());
        assertThat(queryCaptor.getValue().getSqlSegment()).contains("account_type", "username");
        assertThat(queryCaptor.getValue().getParamNameValuePairs().values())
                .contains(AccountType.ADMIN, "admin");
        verify(loginGuardService).clearFailures(AccountType.ADMIN, "admin", "127.0.0.1");
    }

    @Test
    void resetPasswordUpdatesHashWithEmailConditionAndRevokesSessions() {
        UserAccount user = buildAccount(106L, AccountType.USER, AccountStatus.ACTIVE, "old-hash");
        user.setEmail("alice@example.com");
        ResetPasswordRequest request = new ResetPasswordRequest("Alice@Example.com", "123456", "NewPass@2026");

        when(userAccountMapper.selectOne(any())).thenReturn(user);
        when(passwordEncoder.encode("NewPass@2026")).thenReturn("new-hash");
        stubTransactionExecuteWithoutResult();
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);

        authService.resetPassword(request);

        verify(emailCodeService).verifyAndConsume("alice@example.com", EmailCodePurpose.RESET_PASSWORD, "123456", 106L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<UserAccount>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userAccountMapper).update(eq(null), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSegment()).contains("email");
        verify(authSessionService).revokeAllActiveSessions(106L, AccountType.USER);
    }

    @Test
    void changePasswordRequiresActiveSessionAndEmailVerificationForInitialSetup() {
        UserAccount passwordless = buildAccount(107L, AccountType.USER, AccountStatus.ACTIVE, null);
        passwordless.setEmail("oauth@gmail.com");
        ChangePasswordRequest request = new ChangePasswordRequest(null, "123456", "FirstPass@123");
        when(userAccountMapper.selectById(107L)).thenReturn(passwordless);
        when(passwordEncoder.encode("FirstPass@123")).thenReturn("encoded-first");
        stubTransactionExecuteWithoutResult();
        when(userAccountMapper.selectByIdForUpdate(107L)).thenReturn(passwordless);
        when(userAccountMapper.update(eq(null), any())).thenReturn(1);

        authService.changePassword(107L, 9001L, AccountType.USER, request);

        verify(authSessionService, times(2)).requireActiveAccessSession(9001L, 107L, AccountType.USER);
        verify(emailCodeService).verifyAndConsume("oauth@gmail.com", EmailCodePurpose.VERIFY_IDENTITY, "123456", 107L);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaUpdateWrapper<UserAccount>> updateCaptor = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(userAccountMapper).update(eq(null), updateCaptor.capture());
        assertThat(updateCaptor.getValue().getSqlSegment()).contains("password_hash IS NULL");
        verify(authSessionService).revokeAllActiveSessions(107L, AccountType.USER);
    }

    @Test
    void changePasswordRejectsMissingOrUnchangedCurrentPasswordWhenPasswordExists() {
        UserAccount admin = buildAccount(1L, AccountType.ADMIN, AccountStatus.ACTIVE, "old-hash");
        when(userAccountMapper.selectById(1L)).thenReturn(admin);

        assertThatThrownBy(() -> authService.changePassword(
                1L, 8001L, AccountType.ADMIN, new ChangePasswordRequest("", null, "NewPass1!")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.INVALID_CURRENT_PASSWORD);

        when(passwordEncoder.matches("SamePass1!", "old-hash")).thenReturn(true);
        assertThatThrownBy(() -> authService.changePassword(
                1L, 8001L, AccountType.ADMIN, new ChangePasswordRequest("SamePass1!", null, "SamePass1!")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.PASSWORD_UNCHANGED);
        verify(authSessionService, never()).revokeAllActiveSessions(any(Long.class), any());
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

    private void stubTransactionExecute() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<AuthTokenVO> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
    }

    private void stubTransactionExecuteWithoutResult() {
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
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
