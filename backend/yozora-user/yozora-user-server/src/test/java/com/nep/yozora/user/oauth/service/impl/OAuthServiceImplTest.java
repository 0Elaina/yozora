package com.nep.yozora.user.oauth.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.mail.EmailCodeService;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.SecurityReauthRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.oauth.mapper.UserOAuthIdentityMapper;
import com.nep.yozora.user.oauth.model.OAuthAction;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.OAuthStatePayload;
import com.nep.yozora.user.oauth.model.OAuthTicketPayload;
import com.nep.yozora.user.oauth.model.OAuthUserProfile;
import com.nep.yozora.user.oauth.model.UserOAuthIdentity;
import com.nep.yozora.user.oauth.model.dto.OAuthCompleteBindRequest;
import com.nep.yozora.user.oauth.model.dto.OAuthExchangeRequest;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;
import com.nep.yozora.user.oauth.model.vo.OAuthLoginVO;
import com.nep.yozora.user.oauth.provider.OAuthProviderClient;
import com.nep.yozora.user.oauth.provider.OAuthProviderRegistry;
import com.nep.yozora.user.oauth.support.OAuthRedisStore;
import com.nep.yozora.user.security.AccountReauthHelper;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthSessionService;

@ExtendWith(MockitoExtension.class)
class OAuthServiceImplTest {

    @Mock
    private OAuthProviderRegistry providerRegistry;
    @Mock
    private OAuthProviderClient providerClient;
    @Mock
    private OAuthRedisStore redisStore;
    @Mock
    private UserOAuthIdentityMapper oauthIdentityMapper;
    @Mock
    private UserAccountMapper userAccountMapper;
    @Mock
    private UserProfileMapper userProfileMapper;
    @Mock
    private AuthSessionService authSessionService;
    @Mock
    private LoginGuardService loginGuardService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private EmailCodeService emailCodeService;
    @Mock
    private TransactionTemplate transactionTemplate;

    private OAuthServiceImpl oauthService;
    private OAuthProperties.ProviderConfig githubConfig;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserAccount.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserOAuthIdentity.class);
    }

    @BeforeEach
    void setUp() {
        githubConfig = new OAuthProperties.ProviderConfig(
                true, "gh-id", "gh-secret", "http://localhost:8080/api/v1/auth/oauth/github/callback");
        OAuthProperties properties = new OAuthProperties(
                "http://web.localhost:5173/auth/oauth/callback",
                Duration.ofMinutes(5),
                Duration.ofSeconds(60),
                Duration.ofSeconds(5),
                Duration.ofSeconds(10),
                null,
                null,
                githubConfig,
                new OAuthProperties.ProviderConfig(false, null, null, null));
        AccountReauthHelper accountReauthHelper =
                new AccountReauthHelper(loginGuardService, passwordEncoder, emailCodeService);
        oauthService = new OAuthServiceImpl(
                properties,
                providerRegistry,
                redisStore,
                oauthIdentityMapper,
                userAccountMapper,
                userProfileMapper,
                authSessionService,
                accountReauthHelper,
                transactionTemplate);
    }

    @Test
    void handleCallbackExchangesCodeAndRedirectsWithTicket() {
        OAuthStatePayload statePayload = new OAuthStatePayload(
                OAuthAction.LOGIN, OAuthProvider.GITHUB, "verifier-1", "nonce-1", null, null, "/me/profile");
        when(redisStore.consumeState("state-1")).thenReturn(Optional.of(statePayload));
        when(providerRegistry.requireEnabled(OAuthProvider.GITHUB))
                .thenReturn(new OAuthProviderRegistry.ResolvedProvider(providerClient, githubConfig));
        when(providerClient.exchangeCodeForProfile(githubConfig, "code-1", "verifier-1"))
                .thenReturn(new OAuthUserProfile(OAuthProvider.GITHUB, "42", "octocat", "octo@example.com", "Octo"));

        String redirect = oauthService.handleCallback(OAuthProvider.GITHUB, "code-1", "state-1", null);

        assertThat(redirect)
                .startsWith("http://web.localhost:5173/auth/oauth/callback?ticket=")
                .contains("&action=LOGIN");
        ArgumentCaptor<OAuthTicketPayload> ticketCaptor = ArgumentCaptor.forClass(OAuthTicketPayload.class);
        verify(redisStore).saveTicket(anyString(), ticketCaptor.capture());
        assertThat(ticketCaptor.getValue().browserNonce()).isEqualTo("nonce-1");
    }

    @Test
    void handleCallbackRedirectsErrorOnAccessDeniedOrInvalidState() {
        when(redisStore.consumeState("bad")).thenReturn(Optional.empty());
        assertThat(oauthService.handleCallback(OAuthProvider.GITHUB, "c", "bad", null))
                .isEqualTo("http://web.localhost:5173/auth/oauth/callback?error=OAUTH_STATE_INVALID");

        OAuthStatePayload statePayload = new OAuthStatePayload(
                OAuthAction.BIND, OAuthProvider.GITHUB, "v", null, 10L, 20L, "/me/security");
        when(redisStore.consumeState("st-deny")).thenReturn(Optional.of(statePayload));
        assertThat(oauthService.handleCallback(OAuthProvider.GITHUB, null, "st-deny", "access_denied"))
                .isEqualTo("http://web.localhost:5173/auth/oauth/callback?error=OAUTH_ACCESS_DENIED&action=BIND");
    }

    @Test
    void exchangeLoginTicketRejectsMissingOrMismatchedBrowserNonce() {
        assertThatThrownBy(() -> oauthService.exchangeLoginTicket(
                new OAuthExchangeRequest("tk-1", RefreshTokenMode.COOKIE),
                null,
                new ClientMetadata("127.0.0.1", "JUnit")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.OAUTH_TICKET_INVALID);

        OAuthTicketPayload ticket = new OAuthTicketPayload(
                OAuthAction.LOGIN, OAuthProvider.GITHUB, "99", "octo", "octo@example.com", "Octo",
                "nonce-expected", null, null, "/");
        when(redisStore.consumeTicket("tk-csrf")).thenReturn(Optional.of(ticket));

        assertThatThrownBy(() -> oauthService.exchangeLoginTicket(
                new OAuthExchangeRequest("tk-csrf", RefreshTokenMode.COOKIE),
                "nonce-wrong",
                new ClientMetadata("127.0.0.1", "JUnit")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.OAUTH_TICKET_INVALID);
    }

    @Test
    void exchangeLoginTicketRejectsMissingVerifiedEmailForNewUser() {
        OAuthTicketPayload ticket = new OAuthTicketPayload(
                OAuthAction.LOGIN, OAuthProvider.GITHUB, "99", "nomail", null, "NoMail", "nonce-1", null, null, "/");
        when(redisStore.consumeTicket("tk-1")).thenReturn(Optional.of(ticket));
        when(oauthIdentityMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> oauthService.exchangeLoginTicket(
                new OAuthExchangeRequest("tk-1", RefreshTokenMode.COOKIE),
                "nonce-1",
                new ClientMetadata("127.0.0.1", "JUnit")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.OAUTH_EMAIL_REQUIRED);
    }

    @Test
    void exchangeLoginTicketRejectsImplicitAutoLinkWhenEmailAlreadyRegistered() {
        OAuthTicketPayload ticket = new OAuthTicketPayload(
                OAuthAction.LOGIN, OAuthProvider.GOOGLE, "sub-1", "alice@gmail.com", "alice@gmail.com", "Alice",
                "nonce-link", null, null, "/animes");
        UserAccount existing = buildUser(100L, AccountStatus.ACTIVE, "alice@gmail.com", "encoded");

        when(redisStore.consumeTicket("tk-link")).thenReturn(Optional.of(ticket));
        when(oauthIdentityMapper.selectOne(any())).thenReturn(null);
        when(userAccountMapper.selectOne(any())).thenReturn(existing);

        assertThatThrownBy(() -> oauthService.exchangeLoginTicket(
                new OAuthExchangeRequest("tk-link", RefreshTokenMode.COOKIE),
                "nonce-link",
                new ClientMetadata("127.0.0.1", "JUnit")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.EMAIL_ALREADY_EXISTS);
        verify(oauthIdentityMapper, never()).insert(any(UserOAuthIdentity.class));
        verify(authSessionService, never()).create(any(), any());
    }

    @Test
    void exchangeLoginTicketRegistersNewPasswordlessAccountWhenEmailNotFound() {
        OAuthTicketPayload ticket = new OAuthTicketPayload(
                OAuthAction.LOGIN, OAuthProvider.GITHUB, "777", "miku", "miku@example.com", "Miku",
                "nonce-new", null, null, "/");
        AuthTokenVO tokenVO = AuthTokenVO.builder().accessToken("at-new").refreshToken("rt-new").build();

        when(redisStore.consumeTicket("tk-new")).thenReturn(Optional.of(ticket));
        when(oauthIdentityMapper.selectOne(any())).thenReturn(null);
        when(userAccountMapper.selectOne(any())).thenReturn(null);
        stubTransactionExecute();
        when(userAccountMapper.insert(any(UserAccount.class))).thenAnswer(inv -> {
            UserAccount acc = inv.getArgument(0);
            acc.setId(501L);
            return 1;
        });
        when(authSessionService.create(any(UserAccount.class), any())).thenReturn(tokenVO);

        OAuthLoginVO result = oauthService.exchangeLoginTicket(
                new OAuthExchangeRequest("tk-new", RefreshTokenMode.COOKIE),
                "nonce-new",
                new ClientMetadata("127.0.0.1", "JUnit"));

        assertThat(result.accessToken()).isEqualTo("at-new");
        ArgumentCaptor<UserAccount> captor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountMapper).insert(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("miku@example.com");
        assertThat(captor.getValue().getPasswordHash()).isNull();
        verify(userProfileMapper).insert(any(UserProfile.class));
        verify(oauthIdentityMapper).insert(any(UserOAuthIdentity.class));
    }

    @Test
    void createBindAuthorizeUrlVerifiesPasswordOrEmailCodeDependingOnAccountType() {
        UserAccount passworded = buildUser(10L, AccountStatus.ACTIVE, "u@example.com", "encoded-pw");
        when(userAccountMapper.selectById(10L)).thenReturn(passworded);
        when(oauthIdentityMapper.selectOne(any())).thenReturn(null);
        when(providerRegistry.requireEnabled(OAuthProvider.GITHUB))
                .thenReturn(new OAuthProviderRegistry.ResolvedProvider(providerClient, githubConfig));
        when(passwordEncoder.matches("wrong", "encoded-pw")).thenReturn(false);

        assertThatThrownBy(() -> oauthService.createBindAuthorizeUrl(
                10L, 100L, OAuthProvider.GITHUB, new SecurityReauthRequest("wrong", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.INVALID_CURRENT_PASSWORD);
        verify(loginGuardService).recordPasswordVerifyFailure(AccountType.USER, 10L);

        when(passwordEncoder.matches("correct", "encoded-pw")).thenReturn(true);
        when(providerClient.buildAuthorizeUrl(eq(githubConfig), anyString(), anyString()))
                .thenReturn("https://github.com/login/oauth/authorize?state=ok");

        assertThat(oauthService.createBindAuthorizeUrl(
                10L, 100L, OAuthProvider.GITHUB, new SecurityReauthRequest("correct", null)).authorizeUrl())
                .startsWith("https://github.com/");
        verify(loginGuardService).clearPasswordVerifyFailures(AccountType.USER, 10L);

        UserAccount passwordless = buildUser(11L, AccountStatus.ACTIVE, "oauth@gmail.com", null);
        when(userAccountMapper.selectById(11L)).thenReturn(passwordless);
        assertThat(oauthService.createBindAuthorizeUrl(
                11L, 101L, OAuthProvider.GITHUB, new SecurityReauthRequest(null, "123456")).authorizeUrl())
                .startsWith("https://github.com/");
        verify(emailCodeService).verifyAndConsume("oauth@gmail.com", EmailCodePurpose.VERIFY_IDENTITY, "123456", 11L);
        verify(loginGuardService, never()).assertPasswordVerifyNotLocked(AccountType.USER, 11L);
    }

    @Test
    void completeBindTicketRequiresMatchingOwnerAndSession() {
        UserAccount active = buildUser(10L, AccountStatus.ACTIVE, "u@example.com", "pw");
        when(userAccountMapper.selectById(10L)).thenReturn(active);

        OAuthTicketPayload foreignTicket = new OAuthTicketPayload(
                OAuthAction.BIND, OAuthProvider.GITHUB, "55", "dev", "dev@example.com", "Dev",
                null, 99L, 888L, "/me/security");
        when(redisStore.consumeTicket("tk-other")).thenReturn(Optional.of(foreignTicket));

        assertThatThrownBy(() -> oauthService.completeBindTicket(10L, 100L, new OAuthCompleteBindRequest("tk-other")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.OAUTH_TICKET_INVALID);

        OAuthTicketPayload ownTicket = new OAuthTicketPayload(
                OAuthAction.BIND, OAuthProvider.GITHUB, "55", "dev", "dev@example.com", "Dev",
                null, 10L, 100L, "/me/security");
        when(redisStore.consumeTicket("tk-own")).thenReturn(Optional.of(ownTicket));
        when(oauthIdentityMapper.selectOne(any())).thenReturn(null);
        stubTransactionExecute();
        when(userAccountMapper.selectByIdForUpdate(10L)).thenReturn(active);

        OAuthIdentityVO bound = oauthService.completeBindTicket(10L, 100L, new OAuthCompleteBindRequest("tk-own"));
        assertThat(bound.provider()).isEqualTo(OAuthProvider.GITHUB);
        assertThat(bound.providerUsername()).isEqualTo("dev");
    }

    @Test
    void unbindBlocksRemovingLastLoginMethodAndVerifiesIdentityBeforeDelete() {
        UserAccount locked = buildUser(20L, AccountStatus.ACTIVE, null, null);
        UserOAuthIdentity onlyIdentity = new UserOAuthIdentity();
        onlyIdentity.setId(300L);
        onlyIdentity.setUserId(20L);
        onlyIdentity.setProvider(OAuthProvider.GITHUB);

        when(userAccountMapper.selectById(20L)).thenReturn(locked);
        when(oauthIdentityMapper.selectList(any())).thenReturn(List.of(onlyIdentity));

        assertThatThrownBy(() -> oauthService.unbind(20L, 200L, OAuthProvider.GITHUB, null))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(UserApiCode.OAUTH_UNBIND_LAST_LOGIN_METHOD);
        verify(oauthIdentityMapper, never()).deleteById(any(Long.class));

        UserAccount passwordlessWithEmail = buildUser(21L, AccountStatus.ACTIVE, "oauth@gmail.com", null);
        UserOAuthIdentity githubIdentity = new UserOAuthIdentity();
        githubIdentity.setId(301L);
        githubIdentity.setUserId(21L);
        githubIdentity.setProvider(OAuthProvider.GITHUB);
        when(userAccountMapper.selectById(21L)).thenReturn(passwordlessWithEmail);
        when(oauthIdentityMapper.selectList(any())).thenReturn(List.of(githubIdentity));
        stubTransactionExecuteWithoutResult();
        when(userAccountMapper.selectByIdForUpdate(21L)).thenReturn(passwordlessWithEmail);

        oauthService.unbind(21L, 201L, OAuthProvider.GITHUB, new SecurityReauthRequest(null, "654321"));

        verify(emailCodeService).verifyAndConsume("oauth@gmail.com", EmailCodePurpose.VERIFY_IDENTITY, "654321", 21L);
        verify(oauthIdentityMapper).deleteById(301L);
    }

    private void stubTransactionExecute() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            TransactionCallback<Object> callback = invocation.getArgument(0);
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

    private static UserAccount buildUser(Long id, AccountStatus status, String email, String passwordHash) {
        UserAccount account = new UserAccount();
        account.setId(id);
        account.setAccountType(AccountType.USER);
        account.setUsername("u_" + id);
        account.setEmail(email);
        account.setNickname("User " + id);
        account.setPasswordHash(passwordHash);
        account.setRole(RoleCode.USER);
        account.setStatus(status);
        return account;
    }
}
