package com.nep.yozora.user.oauth.service.impl;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.Gender;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.SecurityReauthRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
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
import com.nep.yozora.user.oauth.model.vo.OAuthAuthorizeVO;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;
import com.nep.yozora.user.oauth.model.vo.OAuthLoginVO;
import com.nep.yozora.user.oauth.provider.OAuthProviderRegistry;
import com.nep.yozora.user.oauth.service.OAuthService;
import com.nep.yozora.user.oauth.support.OAuthPkceUtils;
import com.nep.yozora.user.oauth.support.OAuthRedisStore;
import com.nep.yozora.user.security.AccountReauthHelper;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.utils.EmailUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthServiceImpl implements OAuthService {
    private static final int MAX_USERNAME_GENERATE_RETRIES = 3;
    private static final int NICKNAME_MAX_LENGTH = 48;
    private static final String EMAIL_ALREADY_REGISTERED_MESSAGE =
            "该邮箱已注册账号，请使用邮箱登录后前往账号安全绑定第三方账号";

    private final OAuthProperties oauthProperties;
    private final OAuthProviderRegistry providerRegistry;
    private final OAuthRedisStore redisStore;
    private final UserOAuthIdentityMapper oauthIdentityMapper;
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final AuthSessionService authSessionService;
    private final AccountReauthHelper accountReauthHelper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<OAuthProvider> listEnabledProviders() {
        return providerRegistry.listEnabledProviders();
    }

    @Override
    public OAuthAuthorizeVO createLoginAuthorizeUrl(
            OAuthProvider provider, String redirectPath, String browserNonce) {
        if (!StringUtils.hasText(browserNonce)) {
            throw new IllegalArgumentException("OAuth 浏览器绑定凭证不能为空");
        }
        OAuthProviderRegistry.ResolvedProvider resolved = providerRegistry.requireEnabled(provider);
        String state = OAuthPkceUtils.generateOpaqueToken();
        String codeVerifier = OAuthPkceUtils.generateOpaqueToken();
        String codeChallenge = OAuthPkceUtils.computeS256Challenge(codeVerifier);

        redisStore.saveState(state, new OAuthStatePayload(
                OAuthAction.LOGIN,
                provider,
                codeVerifier,
                browserNonce.strip(),
                null,
                null,
                OAuthPkceUtils.sanitizeRedirectPath(redirectPath)));

        String url = resolved.client().buildAuthorizeUrl(resolved.config(), state, codeChallenge);
        return new OAuthAuthorizeVO(url);
    }

    @Override
    public OAuthAuthorizeVO createBindAuthorizeUrl(
            Long userId, Long sessionId, OAuthProvider provider, SecurityReauthRequest reauthRequest) {
        authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
        UserAccount account = requireActiveUser(userId);
        if (findIdentityByUserAndProvider(userId, provider) != null) {
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_ALREADY_BOUND);
        }

        OAuthProviderRegistry.ResolvedProvider resolved = providerRegistry.requireEnabled(provider);
        String currentPassword = reauthRequest != null ? reauthRequest.currentPassword() : null;
        String verificationCode = reauthRequest != null ? reauthRequest.verificationCode() : null;
        accountReauthHelper.verifyCurrentIdentity(account, currentPassword, verificationCode);

        String state = OAuthPkceUtils.generateOpaqueToken();
        String codeVerifier = OAuthPkceUtils.generateOpaqueToken();
        String codeChallenge = OAuthPkceUtils.computeS256Challenge(codeVerifier);

        redisStore.saveState(state, new OAuthStatePayload(
                OAuthAction.BIND,
                provider,
                codeVerifier,
                null,
                userId,
                sessionId,
                "/me/security"));

        String url = resolved.client().buildAuthorizeUrl(resolved.config(), state, codeChallenge);
        return new OAuthAuthorizeVO(url);
    }

    @Override
    public String handleCallback(OAuthProvider provider, String code, String state, String providerError) {
        OAuthStatePayload statePayload = redisStore.consumeState(state).orElse(null);
        if (statePayload == null || statePayload.provider() != provider) {
            return buildFrontendErrorUrl("OAUTH_STATE_INVALID", null);
        }

        if (StringUtils.hasText(providerError)) {
            log.info("用户取消或第三方拒绝 OAuth 授权: provider={}, error={}", provider, providerError);
            return buildFrontendErrorUrl("OAUTH_ACCESS_DENIED", statePayload.action());
        }

        if (!StringUtils.hasText(code)) {
            return buildFrontendErrorUrl(UserApiCode.OAUTH_EXCHANGE_FAILED.code(), statePayload.action());
        }

        OAuthUserProfile profile;
        try {
            OAuthProviderRegistry.ResolvedProvider resolved = providerRegistry.requireEnabled(provider);
            profile = resolved.client().exchangeCodeForProfile(
                    resolved.config(), code.strip(), statePayload.codeVerifier());
        } catch (BusinessException ex) {
            return buildFrontendErrorUrl(ex.getApiCode().code(), statePayload.action());
        }

        String ticket = OAuthPkceUtils.generateOpaqueToken();
        redisStore.saveTicket(ticket, new OAuthTicketPayload(
                statePayload.action(),
                provider,
                profile.providerUserId(),
                profile.providerUsername(),
                profile.verifiedEmail(),
                profile.nickname(),
                statePayload.browserNonce(),
                statePayload.ownerUserId(),
                statePayload.sessionId(),
                statePayload.redirectPath()));

        return UriComponentsBuilder.fromUriString(oauthProperties.frontendCallbackUrl())
                .queryParam("ticket", ticket)
                .queryParam("action", statePayload.action().name())
                .encode()
                .toUriString();
    }

    @Override
    public OAuthLoginVO exchangeLoginTicket(
            OAuthExchangeRequest request, String browserNonce, ClientMetadata client) {
        if (!StringUtils.hasText(browserNonce)) {
            throw new BusinessException(UserApiCode.OAUTH_TICKET_INVALID);
        }

        OAuthTicketPayload ticket = redisStore.consumeTicket(request.ticket())
                .filter(payload -> payload.action() == OAuthAction.LOGIN
                        && constantTimeEquals(payload.browserNonce(), browserNonce.strip()))
                .orElseThrow(() -> new BusinessException(UserApiCode.OAUTH_TICKET_INVALID));

        String redirectPath = OAuthPkceUtils.sanitizeRedirectPath(ticket.redirectPath());

        // 情况 1：该第三方身份已绑定站内账号，直接校验状态并登录
        UserOAuthIdentity bound = findIdentityByProviderUid(ticket.provider(), ticket.providerUserId());
        if (bound != null) {
            return loginBoundUser(bound, ticket, client, redirectPath);
        }

        // 情况 2：未绑定第三方身份，必须具备可信已验证邮箱；若邮箱已存在则拒绝隐式自动关联，引导登录后手动绑定
        if (!StringUtils.hasText(ticket.verifiedEmail())) {
            throw new BusinessException(UserApiCode.OAUTH_EMAIL_REQUIRED);
        }
        String verifiedEmail = EmailUtils.normalize(ticket.verifiedEmail());

        if (findUserByEmail(verifiedEmail) != null) {
            throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS, EMAIL_ALREADY_REGISTERED_MESSAGE);
        }

        return registerOAuthUserAndLogin(ticket, verifiedEmail, client, redirectPath);
    }

    @Override
    public List<OAuthIdentityVO> listUserIdentities(Long userId) {
        requireActiveUser(userId);
        return oauthIdentityMapper.selectList(new LambdaQueryWrapper<UserOAuthIdentity>()
                .eq(UserOAuthIdentity::getUserId, userId)
                .orderByAsc(UserOAuthIdentity::getCreatedAt))
                .stream()
                .map(OAuthIdentityVO::of)
                .toList();
    }

    @Override
    public OAuthIdentityVO completeBindTicket(Long userId, Long sessionId, OAuthCompleteBindRequest request) {
        authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
        requireActiveUser(userId);

        OAuthTicketPayload ticket = redisStore.consumeTicket(request.ticket())
                .filter(payload -> payload.action() == OAuthAction.BIND
                        && userId.equals(payload.ownerUserId())
                        && sessionId.equals(payload.sessionId()))
                .orElseThrow(() -> new BusinessException(UserApiCode.OAUTH_TICKET_INVALID));

        UserOAuthIdentity existingByUid = findIdentityByProviderUid(ticket.provider(), ticket.providerUserId());
        if (existingByUid != null) {
            if (userId.equals(existingByUid.getUserId())) {
                return OAuthIdentityVO.of(existingByUid);
            }
            throw new BusinessException(UserApiCode.OAUTH_ACCOUNT_ALREADY_BOUND);
        }
        if (findIdentityByUserAndProvider(userId, ticket.provider()) != null) {
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_ALREADY_BOUND);
        }

        try {
            UserOAuthIdentity created = transactionTemplate.execute(status -> {
                assertActiveUser(userAccountMapper.selectByIdForUpdate(userId));
                authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
                UserOAuthIdentity identity = buildIdentityEntity(userId, ticket);
                oauthIdentityMapper.insert(identity);
                return identity;
            });
            log.info("用户绑定第三方账号成功: userId={}, provider={}", userId, ticket.provider());
            return OAuthIdentityVO.of(created);
        } catch (DuplicateKeyException ex) {
            UserOAuthIdentity latestByUid = findIdentityByProviderUid(ticket.provider(), ticket.providerUserId());
            if (latestByUid != null && !userId.equals(latestByUid.getUserId())) {
                throw new BusinessException(UserApiCode.OAUTH_ACCOUNT_ALREADY_BOUND);
            }
            throw new BusinessException(UserApiCode.OAUTH_PROVIDER_ALREADY_BOUND);
        }
    }

    @Override
    public void unbind(Long userId, Long sessionId, OAuthProvider provider, SecurityReauthRequest reauthRequest) {
        authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
        UserAccount account = requireActiveUser(userId);
        String originalPasswordHash = account.getPasswordHash();
        String originalEmail = account.getEmail();

        List<UserOAuthIdentity> preIdentities = oauthIdentityMapper.selectList(
                new LambdaQueryWrapper<UserOAuthIdentity>().eq(UserOAuthIdentity::getUserId, userId));
        boolean bound = preIdentities.stream().anyMatch(item -> item.getProvider() == provider);
        if (!bound) {
            return;
        }
        if (!hasOtherLoginMethod(account, preIdentities)) {
            throw new BusinessException(UserApiCode.OAUTH_UNBIND_LAST_LOGIN_METHOD);
        }

        String currentPassword = reauthRequest != null ? reauthRequest.currentPassword() : null;
        String verificationCode = reauthRequest != null ? reauthRequest.verificationCode() : null;
        accountReauthHelper.verifyCurrentIdentity(account, currentPassword, verificationCode);

        transactionTemplate.executeWithoutResult(status -> {
            UserAccount locked = assertActiveUser(userAccountMapper.selectByIdForUpdate(userId));
            authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
            if (!Objects.equals(originalPasswordHash, locked.getPasswordHash())
                    || (!account.hasPassword() && !Objects.equals(originalEmail, locked.getEmail()))) {
                throw new BusinessException(
                        account.hasPassword() ? UserApiCode.INVALID_CURRENT_PASSWORD : UserApiCode.EMAIL_CODE_INVALID);
            }

            List<UserOAuthIdentity> identities = oauthIdentityMapper.selectList(
                    new LambdaQueryWrapper<UserOAuthIdentity>().eq(UserOAuthIdentity::getUserId, userId));
            UserOAuthIdentity target = identities.stream()
                    .filter(item -> item.getProvider() == provider)
                    .findFirst()
                    .orElse(null);
            if (target == null) {
                return;
            }
            if (!hasOtherLoginMethod(locked, identities)) {
                throw new BusinessException(UserApiCode.OAUTH_UNBIND_LAST_LOGIN_METHOD);
            }

            oauthIdentityMapper.deleteById(target.getId());
            log.info("用户解绑第三方账号成功: userId={}, provider={}", userId, provider);
        });
    }

    private static boolean hasOtherLoginMethod(UserAccount account, List<UserOAuthIdentity> identities) {
        return identities.size() > 1
                || account.hasPassword()
                || StringUtils.hasText(account.getEmail());
    }

    private OAuthLoginVO loginBoundUser(
            UserOAuthIdentity bound, OAuthTicketPayload ticket, ClientMetadata client, String redirectPath) {
        UserAccount account = requireActiveUser(bound.getUserId());
        AuthTokenVO tokenVO = transactionTemplate.execute(status -> {
            OffsetDateTime now = TimeUtils.utcNow();
            int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, account.getId())
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getLastLoginAt, now)
                    .set(UserAccount::getUpdatedAt, now));
            if (updated == 0) {
                assertActiveUser(userAccountMapper.selectById(account.getId()));
                throw new BusinessException(UserApiCode.USER_NOT_FOUND);
            }

            if (!Objects.equals(bound.getProviderUsername(), ticket.providerUsername())
                    || !Objects.equals(bound.getProviderEmail(), ticket.verifiedEmail())) {
                oauthIdentityMapper.update(null, new LambdaUpdateWrapper<UserOAuthIdentity>()
                        .eq(UserOAuthIdentity::getId, bound.getId())
                        .set(UserOAuthIdentity::getProviderUsername, ticket.providerUsername())
                        .set(UserOAuthIdentity::getProviderEmail, ticket.verifiedEmail())
                        .set(UserOAuthIdentity::getUpdatedAt, now));
            }
            return authSessionService.create(account, client);
        });
        return OAuthLoginVO.of(tokenVO, redirectPath);
    }

    private OAuthLoginVO registerOAuthUserAndLogin(
            OAuthTicketPayload ticket, String verifiedEmail, ClientMetadata client, String redirectPath) {
        String nickname = resolveNickname(ticket.nickname(), verifiedEmail);

        for (int attempt = 0; attempt < MAX_USERNAME_GENERATE_RETRIES; attempt++) {
            try {
                AuthTokenVO tokenVO = transactionTemplate.execute(status -> {
                    OffsetDateTime now = TimeUtils.utcNow();
                    UserAccount account = new UserAccount();
                    account.setAccountType(AccountType.USER);
                    account.setUsername(EmailUtils.generateUsername());
                    account.setEmail(verifiedEmail);
                    account.setNickname(nickname);
                    account.setPasswordHash(null);
                    account.setRole(RoleCode.USER);
                    account.setStatus(AccountStatus.ACTIVE);
                    account.setLastLoginAt(now);
                    userAccountMapper.insert(account);

                    UserProfile profile = new UserProfile();
                    profile.setUserId(account.getId());
                    profile.setGender(Gender.UNKNOWN);
                    userProfileMapper.insert(profile);

                    oauthIdentityMapper.insert(buildIdentityEntity(account.getId(), ticket));
                    log.info("OAuth 首次登录自动注册成功: userId={}, provider={}, email={}",
                            account.getId(), ticket.provider(), EmailUtils.mask(verifiedEmail));
                    return authSessionService.create(account, client);
                });
                return OAuthLoginVO.of(tokenVO, redirectPath);
            } catch (DuplicateKeyException ex) {
                UserOAuthIdentity concurrentBound = findIdentityByProviderUid(ticket.provider(), ticket.providerUserId());
                if (concurrentBound != null) {
                    return loginBoundUser(concurrentBound, ticket, client, redirectPath);
                }
                if (findUserByEmail(verifiedEmail) != null) {
                    throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS, EMAIL_ALREADY_REGISTERED_MESSAGE);
                }
            }
        }
        throw new BusinessException(UserApiCode.USERNAME_ALREADY_EXISTS);
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (!StringUtils.hasText(expected) || !StringUtils.hasText(actual)) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }

    private UserOAuthIdentity buildIdentityEntity(Long userId, OAuthTicketPayload ticket) {
        UserOAuthIdentity identity = new UserOAuthIdentity();
        identity.setUserId(userId);
        identity.setProvider(ticket.provider());
        identity.setProviderUserId(ticket.providerUserId());
        identity.setProviderUsername(ticket.providerUsername());
        identity.setProviderEmail(ticket.verifiedEmail());
        return identity;
    }

    private String resolveNickname(String candidate, String verifiedEmail) {
        if (StringUtils.hasText(candidate)) {
            String trimmed = candidate.strip();
            return trimmed.length() > NICKNAME_MAX_LENGTH ? trimmed.substring(0, NICKNAME_MAX_LENGTH) : trimmed;
        }
        return EmailUtils.deriveNicknameFromEmail(verifiedEmail);
    }

    private String buildFrontendErrorUrl(String errorCode, OAuthAction action) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(oauthProperties.frontendCallbackUrl())
                .queryParam("error", errorCode);
        if (action != null) {
            builder.queryParam("action", action.name());
        }
        return builder.encode().toUriString();
    }

    private UserOAuthIdentity findIdentityByProviderUid(OAuthProvider provider, String providerUserId) {
        return oauthIdentityMapper.selectOne(new LambdaQueryWrapper<UserOAuthIdentity>()
                .eq(UserOAuthIdentity::getProvider, provider)
                .eq(UserOAuthIdentity::getProviderUserId, providerUserId));
    }

    private UserOAuthIdentity findIdentityByUserAndProvider(Long userId, OAuthProvider provider) {
        return oauthIdentityMapper.selectOne(new LambdaQueryWrapper<UserOAuthIdentity>()
                .eq(UserOAuthIdentity::getUserId, userId)
                .eq(UserOAuthIdentity::getProvider, provider));
    }

    private UserAccount findUserByEmail(String normalizedEmail) {
        return userAccountMapper.selectOne(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, AccountType.USER)
                .eq(UserAccount::getEmail, normalizedEmail));
    }

    private UserAccount requireActiveUser(Long userId) {
        return assertActiveUser(userAccountMapper.selectById(userId));
    }

    private UserAccount assertActiveUser(UserAccount account) {
        if (account == null || account.getAccountType() != AccountType.USER) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }
        switch (account.getStatus()) {
            case ACTIVE -> {
            }
            case BANNED -> throw new BusinessException(UserApiCode.ACCOUNT_BANNED);
            case DISABLED -> throw new BusinessException(UserApiCode.ACCOUNT_DISABLED);
        }
        return account;
    }
}
