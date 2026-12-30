package com.nep.yozora.user.service;

import java.util.Collection;
import java.util.List;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.entity.AuthSession;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.vo.AuthSessionVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;

public interface AuthSessionService {

    /**
     * 创建用户会话并签发认证令牌
     *
     * @param account 用户账户信息
     * @param client  客户端元数据
     * @return 包含访问令牌与刷新令牌的认证令牌视图对象
     */
    AuthTokenVO create(UserAccount account, ClientMetadata client);

    /**
     * 校验并返回当前有效的认证会话
     *
     * @param payload      刷新令牌解析载荷
     * @param expectedType 期望的账户类型
     * @return 校验通过的有效认证会话
     */
    AuthSession requireActiveSession(JwtRefreshPayload payload, AccountType expectedType);

    /**
     * 校验访问令牌对应的当前会话仍处于未吊销且未过期状态（供改密、换绑邮箱等敏感操作调用）
     *
     * @param sessionId    网关透传的会话 ID
     * @param accountId    当前认证账号 ID
     * @param expectedType 期望账号类型
     */
    void requireActiveAccessSession(Long sessionId, Long accountId, AccountType expectedType);

    /**
     * 轮换会话刷新令牌并签发新令牌对
     *
     * @param authSession 当前认证会话实体
     * @param expectedJti 期望的当前刷新令牌唯一标识
     * @param account     用户账户信息
     * @param client      客户端元数据
     * @return 包含新访问令牌与新刷新令牌的认证令牌视图对象
     */
    AuthTokenVO rotate(AuthSession authSession, String expectedJti, UserAccount account,
            ClientMetadata client);

    /**
     * 根据刷新令牌注销对应认证会话
     *
     * @param refreshToken 刷新令牌字符串
     * @param expectedType 期望的账户类型
     */
    void logoutByRefreshToken(String refreshToken, AccountType expectedType);

    /**
     * 查询当前账户下所有未吊销且未过期的活跃会话列表
     *
     * @param currentAccount   当前认证账户信息
     * @param currentSessionId 当前会话主键，用于标记当前会话
     * @return 按创建时间倒序排列的活跃会话视图列表
     */
    List<AuthSessionVO> listActiveSessions(AuthAccount currentAccount, Long currentSessionId);

    /**
     * 吊销当前账户名下的指定认证会话
     *
     * @param currentAccount 当前认证账户信息
     * @param sessionId      待吊销的会话主键
     */
    void revokeOwnedSession(AuthAccount currentAccount, Long sessionId);

    /**
     * 按会话主键吊销未吊销的认证会话
     *
     * @param sessionId 会话主键
     */
    void revokeSessionById(Long sessionId);

    /**
     * 吊销指定账号下所有活跃会话
     *
     * @param accountId   账号ID
     * @param accountType 账号类型
     */
    void revokeAllActiveSessions(Long accountId, AccountType accountType);

    /**
     * 批量吊销指定账号集合下所有活跃会话
     *
     * @param accountIds  账号ID集合
     * @param accountType 账号类型
     */
    void revokeAllActiveSessions(Collection<Long> accountIds, AccountType accountType);
}