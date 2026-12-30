package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.Gender;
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
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.security.AccountReauthHelper;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.utils.EmailUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private static final int MAX_USERNAME_GENERATE_RETRIES = 3;

    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginGuardService loginGuardService;
    private final AccountReauthHelper accountReauthHelper;
    private final JwtTokenCodec jwtTokenCodec;
    private final AuthSessionService authSessionService;
    private final EmailCodeService emailCodeService;
    private final TransactionTemplate transactionTemplate;
    private final FileUrlResolver fileUrlResolver;

    @Override
    public void sendPublicEmailCode(SendEmailCodeRequest request) {
        EmailCodePurpose purpose = request.purpose();
        if (!purpose.isPublicPurpose()) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "当前接口不支持该验证码用途");
        }

        String email = EmailUtils.normalize(request.email());
        UserAccount existing = findUserByEmail(email);
        if (purpose == EmailCodePurpose.REGISTER) {
            if (existing != null) {
                throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS);
            }
            emailCodeService.sendCode(email, purpose, null);
            return;
        }

        // 登录与重置密码场景不向未验证邮箱所有权的调用方披露注册或封禁状态，同时统一施加 60 秒冷却
        if (existing == null || existing.getStatus() != AccountStatus.ACTIVE) {
            emailCodeService.enforceCooldown(email, purpose);
            log.info("跳过公开验证码发送（邮箱未注册或账号不可用）: recipient={}, purpose={}",
                    EmailUtils.mask(email), purpose);
            return;
        }

        emailCodeService.sendCode(email, purpose, existing.getId());
    }

    @Override
    public AuthTokenVO registerUser(RegisterRequest request, ClientMetadata client) {
        String email = EmailUtils.normalize(request.email());
        if (findUserByEmail(email) != null) {
            throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS);
        }

        // 在事务外核销 Redis 一次性验证码，保持数据库事务简短
        emailCodeService.verifyAndConsume(email, EmailCodePurpose.REGISTER, request.code(), null);

        String nickname = StringUtils.hasText(request.nickname())
                ? request.nickname().strip()
                : EmailUtils.deriveNicknameFromEmail(email);
        String encodedPassword = passwordEncoder.encode(request.password());

        // 每次尝试使用独立短事务，避免 PostgreSQL 唯一键冲突后同事务中止导致重查/重试报错
        for (int attempt = 0; attempt < MAX_USERNAME_GENERATE_RETRIES; attempt++) {
            try {
                return transactionTemplate.execute(status -> {
                    UserAccount account = new UserAccount();
                    account.setAccountType(AccountType.USER);
                    account.setUsername(EmailUtils.generateUsername());
                    account.setEmail(email);
                    account.setNickname(nickname);
                    account.setPasswordHash(encodedPassword);
                    account.setRole(RoleCode.USER);
                    account.setStatus(AccountStatus.ACTIVE);
                    account.setLastLoginAt(TimeUtils.utcNow());
                    userAccountMapper.insert(account);

                    UserProfile profile = new UserProfile();
                    profile.setUserId(account.getId());
                    profile.setGender(Gender.UNKNOWN);
                    userProfileMapper.insert(profile);

                    log.info("普通用户邮箱注册成功: userId={}, recipient={}", account.getId(), EmailUtils.mask(email));
                    return authSessionService.create(account, client);
                });
            } catch (DuplicateKeyException ex) {
                if (findUserByEmail(email) != null) {
                    throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS);
                }
            }
        }
        throw new BusinessException(UserApiCode.USERNAME_ALREADY_EXISTS);
    }

    @Override
    public AuthTokenVO loginUser(LoginRequest request, ClientMetadata client) {
        String identifier = EmailUtils.normalizeLoginIdentifier(request.identifier());
        loginGuardService.assertNotLocked(AccountType.USER, identifier, client.ipAddress());

        UserAccount account = EmailUtils.looksLikeEmail(identifier)
                ? findUserByEmail(identifier)
                : findAccountByUsername(AccountType.USER, identifier);

        return authenticateWithPassword(account, identifier, request.password(), AccountType.USER, client);
    }

    @Override
    public AuthTokenVO loginByEmailCode(EmailCodeLoginRequest request, ClientMetadata client) {
        String email = EmailUtils.normalize(request.email());
        loginGuardService.assertNotLocked(AccountType.USER, email, client.ipAddress());

        UserAccount account = findUserByEmail(email);
        if (account == null) {
            loginGuardService.recordFailure(AccountType.USER, email, client.ipAddress());
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
        }

        try {
            emailCodeService.verifyAndConsume(email, EmailCodePurpose.LOGIN, request.code(), account.getId());
        } catch (BusinessException ex) {
            if (ex.getApiCode() == UserApiCode.EMAIL_CODE_INVALID) {
                loginGuardService.recordFailure(AccountType.USER, email, client.ipAddress());
            }
            throw ex;
        }
        assertAccountActive(account);

        AuthTokenVO tokenVO = transactionTemplate.execute(status -> {
            OffsetDateTime now = TimeUtils.utcNow();
            int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, account.getId())
                    .eq(UserAccount::getEmail, email)
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getLastLoginAt, now)
                    .set(UserAccount::getUpdatedAt, now));
            if (updated == 0) {
                UserAccount latest = userAccountMapper.selectById(account.getId());
                if (latest != null && latest.getStatus() != AccountStatus.ACTIVE) {
                    assertAccountActive(latest);
                }
                throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
            }
            return authSessionService.create(account, client);
        });

        loginGuardService.clearFailures(AccountType.USER, email, client.ipAddress());
        return tokenVO;
    }

    @Override
    public AuthTokenVO loginAdmin(AdminLoginRequest request, ClientMetadata client) {
        String username = request.username().strip();
        loginGuardService.assertNotLocked(AccountType.ADMIN, username, client.ipAddress());

        UserAccount account = findAccountByUsername(AccountType.ADMIN, username);
        return authenticateWithPassword(account, username, request.password(), AccountType.ADMIN, client);
    }

    @Override
    public AuthTokenVO refresh(String refreshToken, AccountType expectedType, ClientMetadata client) {
        JwtRefreshPayload payload = jwtTokenCodec.verifyRefreshToken(
                refreshToken, expectedType, UserApiCode.REFRESH_TOKEN_INVALID);

        AuthSession session = authSessionService.requireActiveSession(payload, expectedType);

        UserAccount account = userAccountMapper.selectById(payload.accountId());
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }
        if (account.getStatus() != AccountStatus.ACTIVE) {
            authSessionService.revokeSessionById(session.getId());
            assertAccountActive(account);
        }

        return authSessionService.rotate(session, payload.jti(), account, client);
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        String email = EmailUtils.normalize(request.email());
        UserAccount account = findUserByEmail(email);
        if (account == null) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
        }

        emailCodeService.verifyAndConsume(email, EmailCodePurpose.RESET_PASSWORD, request.code(), account.getId());
        assertAccountActive(account);
        String encodedPassword = passwordEncoder.encode(request.newPassword());

        transactionTemplate.executeWithoutResult(status -> {
            OffsetDateTime now = TimeUtils.utcNow();
            int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, account.getId())
                    .eq(UserAccount::getEmail, email)
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getPasswordHash, encodedPassword)
                    .set(UserAccount::getUpdatedAt, now));
            if (updated == 0) {
                UserAccount latest = userAccountMapper.selectById(account.getId());
                if (latest != null && latest.getStatus() != AccountStatus.ACTIVE) {
                    assertAccountActive(latest);
                }
                throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID);
            }
            authSessionService.revokeAllActiveSessions(account.getId(), AccountType.USER);
        });

        log.info("用户通过邮箱验证码重置密码并吊销全部活跃会话: userId={}, recipient={}",
                account.getId(), EmailUtils.mask(email));
    }

    @Override
    public void changePassword(Long accountId, Long sessionId, AccountType expectedType, ChangePasswordRequest request) {
        authSessionService.requireActiveAccessSession(sessionId, accountId, expectedType);

        UserAccount account = userAccountMapper.selectById(accountId);
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }
        assertAccountActive(account);

        String originalPasswordHash = account.getPasswordHash();
        String originalEmail = account.getEmail();
        accountReauthHelper.verifyCurrentIdentity(account, request.currentPassword(), request.verificationCode());
        if (account.hasPassword() && request.newPassword().equals(request.currentPassword())) {
            throw new BusinessException(UserApiCode.PASSWORD_UNCHANGED);
        }

        String encodedNewPassword = passwordEncoder.encode(request.newPassword());
        transactionTemplate.executeWithoutResult(status -> {
            UserAccount locked = userAccountMapper.selectByIdForUpdate(accountId);
            if (locked == null || locked.getAccountType() != expectedType) {
                throw new BusinessException(UserApiCode.USER_NOT_FOUND);
            }
            assertAccountActive(locked);
            authSessionService.requireActiveAccessSession(sessionId, accountId, expectedType);

            if (!Objects.equals(originalPasswordHash, locked.getPasswordHash())
                    || (!account.hasPassword() && !Objects.equals(originalEmail, locked.getEmail()))) {
                throw new BusinessException(
                        account.hasPassword() ? UserApiCode.INVALID_CURRENT_PASSWORD : UserApiCode.EMAIL_CODE_INVALID);
            }

            OffsetDateTime now = TimeUtils.utcNow();
            LambdaUpdateWrapper<UserAccount> updateWrapper = new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, accountId)
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getPasswordHash, encodedNewPassword)
                    .set(UserAccount::getUpdatedAt, now);
            if (originalPasswordHash != null) {
                updateWrapper.eq(UserAccount::getPasswordHash, originalPasswordHash);
            } else {
                updateWrapper.isNull(UserAccount::getPasswordHash)
                        .eq(UserAccount::getEmail, originalEmail);
            }

            int updated = userAccountMapper.update(null, updateWrapper);
            if (updated == 0) {
                throw new BusinessException(
                        account.hasPassword() ? UserApiCode.INVALID_CURRENT_PASSWORD : UserApiCode.EMAIL_CODE_INVALID);
            }
            authSessionService.revokeAllActiveSessions(accountId, expectedType);
        });
        log.info("账号更新密码成功并已全量吊销活跃会话: accountId={}, accountType={}", accountId, expectedType);
    }

    @Override
    public AuthAccountVO getCurrentAccount(Long accountId, AccountType expectedType) {
        UserAccount account = userAccountMapper.selectById(accountId);
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        assertAccountActive(account);
        return AuthAccountVO.of(account, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey()));
    }

    private AuthTokenVO authenticateWithPassword(
            UserAccount account,
            String guardIdentifier,
            String rawPassword,
            AccountType expectedType,
            ClientMetadata client) {
        if (account == null || !account.hasPassword() || !passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
            loginGuardService.recordFailure(expectedType, guardIdentifier, client.ipAddress());
            throw new BusinessException(UserApiCode.INVALID_CREDENTIALS);
        }
        assertAccountActive(account);

        AuthTokenVO tokenVO = transactionTemplate.execute(status -> {
            OffsetDateTime now = TimeUtils.utcNow();
            int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, account.getId())
                    .eq(UserAccount::getPasswordHash, account.getPasswordHash())
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getLastLoginAt, now)
                    .set(UserAccount::getUpdatedAt, now));

            if (updated == 0) {
                UserAccount latest = userAccountMapper.selectById(account.getId());
                if (latest != null && latest.getStatus() != AccountStatus.ACTIVE) {
                    assertAccountActive(latest);
                }
                throw new BusinessException(UserApiCode.INVALID_CREDENTIALS);
            }
            return authSessionService.create(account, client);
        });

        loginGuardService.clearFailures(expectedType, guardIdentifier, client.ipAddress());
        return tokenVO;
    }

    private UserAccount findUserByEmail(String normalizedEmail) {
        return userAccountMapper.selectOne(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, AccountType.USER)
                .eq(UserAccount::getEmail, normalizedEmail));
    }

    private UserAccount findAccountByUsername(AccountType accountType, String username) {
        return userAccountMapper.selectOne(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, accountType)
                .eq(UserAccount::getUsername, username));
    }

    private void assertAccountActive(UserAccount account) {
        switch (account.getStatus()) {
            case ACTIVE -> {
            }
            case BANNED -> throw new BusinessException(UserApiCode.ACCOUNT_BANNED);
            case DISABLED -> throw new BusinessException(UserApiCode.ACCOUNT_DISABLED);
        }
    }
}
