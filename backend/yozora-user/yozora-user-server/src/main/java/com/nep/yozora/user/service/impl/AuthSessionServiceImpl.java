package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.AuthProperties;
import com.nep.yozora.user.constants.UserRedisConstants;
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
    private final RedisHelper redisHelper;
    private final AuthProperties authProperties;

    /**
     * 创建用户会话并签发认证令牌
     *
     * @param account 用户账户信息
     * @param client  客户端元数据
     * @return 包含访问令牌与刷新令牌的认证令牌视图对象
     */
    @Override
    public AuthTokenVO create(UserAccount account, ClientMetadata client) {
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
     * 校验并返回当前有效的认证会话
     *
     * @param payload      刷新令牌解析载荷
     * @param expectedType 期望的账户类型
     * @return 校验通过的有效认证会话
     */
    @Override
    public AuthSession requireActiveSession(JwtRefreshPayload payload, AccountType expectedType) {
        // 按会话主键查询会话记录并获取当前UTC时间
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
        return session;
    }

    @Override
    public void requireActiveAccessSession(Long sessionId, Long accountId, AccountType expectedType) {
        if (sessionId == null || accountId == null || expectedType == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "当前登录会话已失效，请重新登录");
        }
        AuthSession session = authSessionMapper.selectById(sessionId);
        OffsetDateTime now = TimeUtils.utcNow();
        if (session == null
                || !session.getAccountId().equals(accountId)
                || session.getAccountType() != expectedType
                || session.getRevokedAt() != null
                || !session.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ApiCode.UNAUTHORIZED, "当前登录会话已失效，请重新登录");
        }
    }

    /**
     * 轮换会话刷新令牌并签发新令牌对，支持并发刷新宽限期复用
     *
     * @param authSession 当前认证会话实体
     * @param expectedJti 期望的当前刷新令牌唯一标识
     * @param account     用户账户信息
     * @param client      客户端元数据
     * @return 包含新访问令牌与新刷新令牌的认证令牌视图对象
     */
    @Override
    public AuthTokenVO rotate(AuthSession authSession, String expectedJti, UserAccount account,
            ClientMetadata client) {
        // 构造刷新令牌宽限期缓存键
        String graceKey = UserRedisConstants.refreshGraceKey(expectedJti);

        // 检查宽限期缓存中是否存在已轮换的新令牌标识，否则视为非法重放
        if (!expectedJti.equals(authSession.getRefreshJti())) {
            String graceNewJti = redisHelper.template().opsForValue().get(graceKey);
            if (authSession.getRefreshJti().equals(graceNewJti)) {
                return issueTokenPair(
                        account,
                        authSession.getId(),
                        authSession.getRefreshJti(),
                        authSession.getExpiresAt());
            }
            log.warn("检测到已作废刷新令牌重放，强制吊销会话: sessionId={}, accountId={}", authSession.getId(),
                    authSession.getAccountId());
            revokeSessionById(authSession.getId());
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        // 生成新的刷新令牌唯一标识并获取当前时间
        OffsetDateTime now = TimeUtils.utcNow();
        String newJti = UUID.randomUUID().toString();

        // 通过Redis原子占位确定本次并发刷新的统一目标令牌标识
        String targetJti;
        if (redisHelper.setIfAbsent(graceKey, newJti, authProperties.refreshGraceTtl())) {
            targetJti = newJti;
        } else {
            targetJti = redisHelper.template().opsForValue().get(graceKey);
        }

        // 兜底处理缓存读取为空的情况
        if (!StringUtils.hasText(targetJti)) {
            targetJti = newJti;
        }

        // 计算轮换后的刷新令牌过期时间
        OffsetDateTime newExpiresAt = now.plus(jwtTokenCodec.refreshTtl());

        // 基于旧令牌标识作为乐观锁条件更新会话，防止并发刷新或已吊销会话继续轮换
        int updated = authSessionMapper.update(null, new LambdaUpdateWrapper<AuthSession>()
                .eq(AuthSession::getId, authSession.getId())
                .eq(AuthSession::getRefreshJti, expectedJti)
                .isNull(AuthSession::getRevokedAt)
                .set(AuthSession::getRefreshJti, targetJti)
                .set(AuthSession::getExpiresAt, newExpiresAt)
                .set(AuthSession::getIpAddress, client.ipAddress())
                .set(AuthSession::getUserAgent, client.userAgent())
                .set(AuthSession::getUpdatedAt, now));

        // 更新成功则直接签发新令牌对
        if (updated > 0) {
            return issueTokenPair(account, authSession.getId(), targetJti, newExpiresAt);
        }

        // 并发更新未命中时回查最新会话，若已成功切换为目标标识则复用签发
        AuthSession latest = authSessionMapper.selectById(authSession.getId());
        if (latest != null && latest.getRevokedAt() == null && targetJti.equals(latest.getRefreshJti())) {
            return issueTokenPair(account, latest.getId(), latest.getRefreshJti(), latest.getExpiresAt());
        }
        throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
    }

    /**
     * 根据刷新令牌注销对应认证会话
     *
     * @param refreshToken 刷新令牌字符串
     * @param expectedType 期望的账户类型
     */
    @Override
    public void logoutByRefreshToken(String refreshToken, AccountType expectedType) {
        if (!StringUtils.hasText(refreshToken)) {
            return;
        }

        // 解析并校验刷新令牌载荷
        JwtRefreshPayload payload;
        try {
            payload = jwtTokenCodec.verifyRefreshToken(refreshToken, expectedType,
                    UserApiCode.REFRESH_TOKEN_INVALID);
        } catch (BusinessException ex) {
            return;
        }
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
     * @param accountId   账号ID
     * @param accountType 账号类型
     */
    @Override
    public void revokeAllActiveSessions(Long accountId, AccountType accountType) {
        // 获取当前UTC时间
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
     * @param accountIds  账号ID集合
     * @param accountType 账号类型
     */
    @Override
    public void revokeAllActiveSessions(Collection<Long> accountIds, AccountType accountType) {
        // 账号集合为空时直接返回
        if (accountIds == null || accountIds.isEmpty()) {
            return;
        }

        // 获取当前UTC时间，批量将未吊销的会话标记为已吊销并更新时间戳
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
        // 构造认证账户上下文并分别签发访问令牌与刷新令牌
        AuthAccount authAccount = new AuthAccount(account.getId(), account.getAccountType(), account.getRole().name());
        String accessToken = jwtTokenCodec.issueAccessToken(authAccount, sessionId);
        String refreshToken = jwtTokenCodec.issueRefreshToken(
                account.getId(), account.getAccountType(), sessionId, refreshJti, refreshExpiresAt);
        // 封装令牌、过期时长及账户视图信息返回
        return AuthTokenVO.builder()
                .accessToken(accessToken)
                .expiresIn(jwtTokenCodec.accessExpiresInSeconds())
                .refreshToken(refreshToken)
                .refreshExpiresIn(jwtTokenCodec.refreshTtl().toSeconds())
                .account(AuthAccountVO.of(account, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey())))
                .build();
    }
}