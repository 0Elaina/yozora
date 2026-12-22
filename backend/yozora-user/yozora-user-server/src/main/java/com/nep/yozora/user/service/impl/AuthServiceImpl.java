package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.Gender;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.AuthSessionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginGuardService loginGuardService;
    private final JwtTokenCodec jwtTokenCodec;
    private final AuthSessionService authSessionService;
    private final TransactionTemplate transactionTemplate;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 注册普通用户并初始化资料与登录会话
     *
     * @param request 注册请求参数
     * @param client  客户端元数据
     * @return 注册成功后签发的认证令牌视图对象
     */
    @Override
    @Transactional
    public AuthTokenVO registerUser(RegisterRequest request, ClientMetadata client) {
        // 清理首尾空白并在昵称为空时默认使用用户名
        String username = request.username().strip();
        String nickname = StringUtils.hasText(request.nickname()) ? request.nickname().strip() : username;

        // 组装普通用户账户实体并加密密码
        UserAccount account = new UserAccount();
        account.setAccountType(AccountType.USER);
        account.setUsername(username);
        account.setNickname(nickname);
        account.setPasswordHash(passwordEncoder.encode(request.password()));
        account.setRole(RoleCode.USER);
        account.setStatus(AccountStatus.ACTIVE);
        account.setLastLoginAt(TimeUtils.utcNow());

        try {
            userAccountMapper.insert(account);
        } catch (DuplicateKeyException ex) {
            // 捕获唯一索引冲突并转换为用户名已存在业务异常
            throw new BusinessException(UserApiCode.USERNAME_ALREADY_EXISTS);
        }

        // 初始化默认用户扩展资料记录
        UserProfile profile = new UserProfile();
        profile.setUserId(account.getId());
        profile.setGender(Gender.UNKNOWN);
        userProfileMapper.insert(profile);

        // 注册完成直接创建会话并签发令牌对
        log.info("普通用户注册成功: userId={}, username={}", account.getId(), username);
        return authSessionService.create(account, client);
    }

    /**
     * 校验用户凭证并执行登录，成功后创建会话并签发认证令牌
     *
     * @param request      登录请求参数
     * @param expectedType 期望的账户类型
     * @param client       客户端元数据
     * @return 登录成功后签发的认证令牌视图对象
     */
    @Override
    public AuthTokenVO login(LoginRequest request, AccountType expectedType, ClientMetadata client) {
        // 去除用户名首尾空白字符
        String username = request.username().strip();

        // 校验当前登录主体是否未触发防爆破锁定
        loginGuardService.assertNotLocked(expectedType, username, client.ipAddress());

        // 按账户类型与用户名查询目标账户
        UserAccount account = userAccountMapper.selectOne(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, expectedType)
                .eq(UserAccount::getUsername, username));

        // 账户不存在或密码不匹配时记录失败次数并抛出凭证无效异常
        if (account == null || !passwordEncoder.matches(request.password(), account.getPasswordHash())) {
            loginGuardService.recordFailure(expectedType, username, client.ipAddress());
            throw new BusinessException(UserApiCode.INVALID_CREDENTIALS);
        }

        // 校验账户是否处于正常可用状态
        assertAccountActive(account);

        // 在事务中更新登录时间并创建会话签发令牌
        AuthTokenVO tokenVO = transactionTemplate.execute(status -> {
            // 获取当前 UTC 时间并以密码哈希与 ACTIVE 状态作条件更新，防止并发改密或封禁后登录仍创建会话
            OffsetDateTime now = TimeUtils.utcNow();
            int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, account.getId())
                    .eq(UserAccount::getPasswordHash, account.getPasswordHash())
                    .eq(UserAccount::getStatus, AccountStatus.ACTIVE)
                    .set(UserAccount::getLastLoginAt, now)
                    .set(UserAccount::getUpdatedAt, now));

            // 更新行数为 0 说明期间凭证或账号状态已变更，回查区分异常原因
            if (updated == 0) {
                UserAccount latest = userAccountMapper.selectById(account.getId());
                if (latest != null && latest.getStatus() != AccountStatus.ACTIVE) {
                    assertAccountActive(latest);
                }
                throw new BusinessException(UserApiCode.INVALID_CREDENTIALS);
            }

            // 创建会话并签发认证令牌
            return authSessionService.create(account, client);
        });

        // 登录成功后清除历史登录失败记录
        loginGuardService.clearFailures(expectedType, username, client.ipAddress());

        return tokenVO;
    }

    /**
     * 校验刷新令牌并轮换签发新的认证令牌对
     *
     * @param refreshToken 刷新令牌
     * @param expectedType 期望的账户类型
     * @param client       客户端元数据
     * @return 轮换后的认证令牌视图对象
     */
    @Override
    public AuthTokenVO refresh(String refreshToken, AccountType expectedType, ClientMetadata client) {
        // 解析刷新令牌并校验对应会话处于有效状态
        JwtRefreshPayload payload = jwtTokenCodec.verifyRefreshToken(
                refreshToken, expectedType, UserApiCode.REFRESH_TOKEN_INVALID);

        AuthSession session = authSessionService.requireActiveSession(payload, expectedType);

        // 查询账户并校验存在性与账户类型一致
        UserAccount account = userAccountMapper.selectById(payload.accountId());
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }
        // 账户状态异常时吊销当前会话并抛出对应业务异常
        if (account.getStatus() != AccountStatus.ACTIVE) {
            authSessionService.revokeSessionById(session.getId());
            assertAccountActive(account);
        }

        // 轮换刷新令牌标识并签发新的令牌对
        return authSessionService.rotate(session, payload.jti(), account, client);
    }

    /**
     * 修改账号密码并吊销所有活跃会话
     *
     * @param accountId    账号 ID
     * @param expectedType 预期账号类型
     * @param request      修改密码请求参数
     */
    @Override
    @Transactional
    public void changePassword(Long accountId, AccountType expectedType, ChangePasswordRequest request) {
        // 查询账号并校验账号类型是否匹配
        UserAccount account = userAccountMapper.selectById(accountId);
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 校验账号是否处于正常可用状态
        assertAccountActive(account);

        // 校验当前密码是否正确
        if (!passwordEncoder.matches(request.currentPassword(), account.getPasswordHash())) {
            throw new BusinessException(UserApiCode.INVALID_CURRENT_PASSWORD);
        }

        // 校验新密码是否与当前密码相同
        if (request.newPassword().equals(request.currentPassword())) {
            throw new BusinessException(UserApiCode.PASSWORD_UNCHANGED);
        }

        // 获取当前 UTC 时间
        OffsetDateTime now = TimeUtils.utcNow();

        // 更新加密后的新密码与更新时间
        int updated = userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, account.getId())
                .eq(UserAccount::getPasswordHash, account.getPasswordHash())
                .set(UserAccount::getPasswordHash, passwordEncoder.encode(request.newPassword()))
                .set(UserAccount::getUpdatedAt, now));
        if (updated == 0) {
            throw new BusinessException(UserApiCode.INVALID_CURRENT_PASSWORD);
        }

        // 吊销该账号下所有活跃会话，强制重新登录
        authSessionService.revokeAllActiveSessions(account.getId(), expectedType);
        log.info("账号修改密码成功并已全量吊销活跃会话: accountId={}, accountType={}", account.getId(), expectedType);
    }

    /**
     * 获取当前登录账号信息
     *
     * @param accountId    账号 ID
     * @param expectedType 期望的账号类型
     * @return 当前账号视图对象
     */
    @Override
    public AuthAccountVO getCurrentAccount(Long accountId, AccountType expectedType) {
        // 查询账号并校验账号是否存在及类型是否匹配
        UserAccount account = userAccountMapper.selectById(accountId);
        if (account == null || account.getAccountType() != expectedType) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 校验账号状态正常后转换为视图对象返回
        assertAccountActive(account);
        return AuthAccountVO.of(account, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey()));
    }

    /**
     * 校验账户状态是否为正常可用，异常状态时抛出对应业务异常
     *
     * @param account 待校验的用户账户
     */
    private void assertAccountActive(UserAccount account) {
        switch (account.getStatus()) {
            case ACTIVE -> {
            }
            case BANNED -> throw new BusinessException(UserApiCode.ACCOUNT_BANNED);
            case DISABLED -> throw new BusinessException(UserApiCode.ACCOUNT_DISABLED);
        }
    }

}