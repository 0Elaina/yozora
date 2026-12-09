package com.nep.yozora.user.service;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RefreshTokenRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;

public interface AuthService {

    /**
     * 注册普通用户并初始化资料与登录会话
     *
     * @param request 注册请求参数
     * @param client  客户端元数据
     * @return 注册成功后签发的认证令牌视图对象
     */
    AuthTokenVO registerUser(RegisterRequest request, ClientMetadata client);

    /**
     * 校验用户凭证并执行登录，成功后创建会话并签发认证令牌
     *
     * @param request      登录请求参数
     * @param expectedType 期望的账户类型
     * @param client       客户端元数据
     * @return 登录成功后签发的认证令牌视图对象
     */
    AuthTokenVO login(LoginRequest request, AccountType expectedType, ClientMetadata client);

    /**
     * 校验刷新令牌并轮换签发新的认证令牌对
     *
     * @param request      刷新令牌请求参数
     * @param expectedType 期望的账户类型
     * @param client       客户端元数据
     * @return 轮换后的认证令牌视图对象
     */
    AuthTokenVO refresh(RefreshTokenRequest request, AccountType expectedType, ClientMetadata client);

    /**
     * 修改账号密码并吊销所有活跃会话
     *
     * @param accountId    账号 ID
     * @param expectedType 预期账号类型
     * @param request      修改密码请求参数
     */
    void changePassword(Long accountId, AccountType expectedType, ChangePasswordRequest request);

    /**
     * 获取当前登录账号信息
     *
     * @param accountId    账号 ID
     * @param expectedType 期望的账号类型
     * @return 当前账号视图对象
     */
    AuthAccountVO getCurrentAccount(Long accountId, AccountType expectedType);
}
