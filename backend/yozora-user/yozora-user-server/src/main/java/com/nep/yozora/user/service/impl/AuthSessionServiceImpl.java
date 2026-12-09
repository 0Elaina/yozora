package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.mapper.AuthSessionMapper;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthSessionVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.service.AuthSessionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthSessionServiceImpl implements AuthSessionService {
    private final AuthSessionMapper authSessionMapper;
    private final JwtTokenCodec jwtTokenCodec;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 创建用户会话并签发认证令牌
     *
     * @param account 用户账户信息
     * @param client  客户端元数据
     * @return 包含访问令牌与刷新令牌的认证令牌视图对象
     */
    @Override
    public AuthTokenVO createSessionAndIssueTokens(UserAccount account, ClientMetadata client) {
        // 生成刷新令牌唯一标识并计算会话过期时间
        String refreshJti = UUID.randomUUID().toString();
        OffsetDateTime expiresAt = TimeUtils.utcNow().plus(jwtTokenCodec.refreshTtl());

        // 组装并持久化认证会话记录
        AuthSession session = new AuthSession();
        session.setAccountId(account.getId());
        session.setAccountType(account.getAccountType());
        session.setRefreshJti(refreshJti);
        session.setIpAddress(client.ipAddress());
        session.setUserAgent(client.userAgent());
        session.setExpiresAt(expiresAt);
        authSessionMapper.insert(session);

        // 基于新建会话签发令牌对
        return issueTokenPair(account, session.getId(), refreshJti, expiresAt);
    }

    /**
     * 校验并返回当前有效的认证会话，检测到刷新令牌重放时自动吊销会话
     *
     * @param payload      刷新令牌解析载荷
     * @param expectedType 期望的账户类型
     * @return 校验通过的有效认证会话
     */
    @Override
    public AuthSession requireActiveSession(JwtRefreshPayload payload, AccountType expectedType) {
        AuthSession session = authSessionMapper.selectById(payload.sessionId());
        OffsetDateTime now = TimeUtils.utcNow();

        // 校验会话存在性、归属一致性、吊销状态及有效期
        if (session == null ||
                !session.getAccountId().equals(payload.accountId()) ||
                session.getAccountType() != expectedType ||
                session.getRevokedAt() != null ||
                !session.getExpiresAt().isAfter(now)) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        // 校验刷新令牌唯一标识，不匹配则判定为旧令牌重放并立即吊销会话
        if (!payload.jti().equals(session.getRefreshJti())) {
            log.warn("检测到已作废刷新令牌重放，强制吊销会话: sessionId={}, accountId={}", session.getId(), session.getAccountId());
            revokeSessionById(session.getId());
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }
        return session;
    }

    /**
     * 轮换会话刷新令牌并签发新令牌对
     *
     * @param sessionId   会话主键
     * @param expectedJti 期望的当前刷新令牌唯一标识
     * @param account     用户账户信息
     * @param client      客户端元数据
     * @return 包含新访问令牌与新刷新令牌的认证令牌视图对象
     */
    @Override
    public AuthTokenVO rotateAndIssueTokens(Long sessionId, String expectedJti, UserAccount account,
            ClientMetadata client) {
        // 生成新的刷新令牌唯一标识并计算新的过期时间
        OffsetDateTime now = TimeUtils.utcNow();
        String newJti = UUID.randomUUID().toString();
        OffsetDateTime newExpiresAt = now.plus(jwtTokenCodec.refreshTtl());

        // 基于旧令牌标识作为乐观锁条件更新会话，防止并发刷新或已吊销会话继续轮换
        int updated = authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, sessionId)
                .eq(AuthSession::getRefreshJti, expectedJti)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRefreshJti, newJti)
                .set(AuthSession::getExpiresAt, newExpiresAt)
                .set(AuthSession::getIpAddress, client.ipAddress())
                .set(AuthSession::getUserAgent, client.userAgent())
                .set(AuthSession::getUpdatedAt, now));

        // 未命中更新说明令牌已被轮换或会话已失效
        if (updated == 0) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }
        // 基于新标识与新有效期签发令牌对
        return issueTokenPair(account, sessionId, newJti, newExpiresAt);
    }

    /**
     * 根据刷新令牌注销对应认证会话
     *
     * @param refreshToken 刷新令牌字符串
     * @param expectedType 期望的账户类型
     */
    @Override
    public void logoutByRefreshToken(String refreshToken, AccountType expectedType) {
        // 解析并校验刷新令牌载荷
        JwtRefreshPayload payload = jwtTokenCodec.verifyRefreshToken(refreshToken, expectedType,
                UserApiCode.REFRESH_TOKEN_INVALID);
        OffsetDateTime now = TimeUtils.utcNow();

        // 按会话归属条件吊销尚未注销的会话记录
        authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, payload.sessionId())
                .eq(AuthSession::getAccountId, payload.accountId())
                .eq(AuthSession::getAccountType, expectedType)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRevokedAt, now)
                .set(AuthSession::getUpdatedAt, now));
    }

    /**
     * 查询当前账户下所有未吊销且未过期的活跃会话列表
     *
     * @param currentAccount   当前认证账户信息
     * @param currentSessionId 当前会话主键，用于标记当前会话
     * @return 按创建时间倒序排列的活跃会话视图列表
     */
    @Override
    public List<AuthSessionVO> listActiveSessions(AuthAccount currentAccount, Long currentSessionId) {
        // 查询当前账户名下未吊销且尚未过期的会话记录
        List<AuthSession> sessions = authSessionMapper.selectList(new LambdaQueryWrapper<AuthSession>()
                .eq(AuthSession::getAccountId, currentAccount.accountId())
                .eq(AuthSession::getAccountType, currentAccount.accountType())
                .isNull(AuthSession::getRevokedAt)
                .gt(AuthSession::getExpiresAt, TimeUtils.utcNow())
                .orderByDesc(AuthSession::getCreatedAt));

        // 转换为会话视图对象并标识当前所在会话
        return sessions.stream().map(s -> AuthSessionVO.of(s, currentSessionId)).toList();
    }

    /**
     * 吊销当前账户名下的指定认证会话
     *
     * @param currentAccount 当前认证账户信息
     * @param sessionId      待吊销的会话主键
     */
    @Override
    public void revokeOwnedSession(AuthAccount currentAccount, Long sessionId) {
        AuthSession session = authSessionMapper.selectById(sessionId);
        // 校验会话存在且归属于当前账户，防止越权操作他人会话
        if (session == null ||
                !session.getAccountId().equals(currentAccount.accountId()) ||
                session.getAccountType() != currentAccount.accountType()) {
            throw new BusinessException(UserApiCode.SESSION_NOT_FOUND);
        }
        // 仅在会话尚未吊销时执行吊销操作，保证接口幂等
        if (session.getRevokedAt() == null) {
            revokeSessionById(sessionId);
        }
    }

    /**
     * 按会话主键吊销未吊销的认证会话
     *
     * @param sessionId 会话主键
     */
    @Override
    public void revokeSessionById(Long sessionId) {
        OffsetDateTime now = TimeUtils.utcNow();
        // 仅更新尚未吊销的会话记录，避免重复覆盖吊销时间
        authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, sessionId)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRevokedAt, now)
                .set(AuthSession::getUpdatedAt, now));
    }

    /**
     * 吊销指定账号下所有活跃会话
     *
     * @param accountId   账号 ID
     * @param accountType 账号类型
     */
    @Override
    public void revokeAllActiveSessions(Long accountId, AccountType accountType) {
        // 获取当前 UTC 时间
        OffsetDateTime now = TimeUtils.utcNow();

        // 批量将未吊销的会话标记为已吊销并更新时间戳
        authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getAccountId, accountId)
                .eq(AuthSession::getAccountType, accountType)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRevokedAt, now)
                .set(AuthSession::getUpdatedAt, now));
    }

    /**
     * 批量吊销指定账号集合下所有活跃会话
     *
     * @param accountIds  账号 ID 集合
     * @param accountType 账号类型
     */
    @Override
    public void revokeAllActiveSessions(Collection<Long> accountIds, AccountType accountType) {
        // 账号集合为空时直接返回
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }

        // 获取当前 UTC 时间，批量将未吊销的会话标记为已吊销并更新时间戳
        OffsetDateTime now = TimeUtils.utcNow();
        authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .in(AuthSession::getAccountId, accountIds)
                .eq(AuthSession::getAccountType, accountType)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRevokedAt, now)
                .set(AuthSession::getUpdatedAt, now));
    }

    /**
     * 签发访问令牌与刷新令牌对并组装返回视图
     *
     * @param account          用户账户信息
     * @param sessionId        会话主键
     * @param refreshJti       刷新令牌唯一标识
     * @param refreshExpiresAt 刷新令牌过期时间
     * @return 认证令牌视图对象
     */
    private AuthTokenVO issueTokenPair(UserAccount account, Long sessionId, String refreshJti,
            OffsetDateTime refreshExpiresAt) {
        // 分别签发访问令牌与刷新令牌并封装过期时长及账户信息
        AuthAccount authAccount = new AuthAccount(account.getId(), account.getAccountType(), account.getRole().name());
        String accessToken = jwtTokenCodec.issueAccessToken(authAccount, sessionId);
        String refreshToken = jwtTokenCodec.issueRefreshToken(
                account.getId(), account.getAccountType(), sessionId, refreshJti, refreshExpiresAt);
        return AuthTokenVO.builder()
                .accessToken(accessToken)
                .expiresIn(jwtTokenCodec.accessExpiresInSeconds())
                .refreshToken(refreshToken)
                .refreshExpiresIn(jwtTokenCodec.refreshTtl().toSeconds())
                .account(AuthAccountVO.of(account, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey())))
                .build();
    }
}