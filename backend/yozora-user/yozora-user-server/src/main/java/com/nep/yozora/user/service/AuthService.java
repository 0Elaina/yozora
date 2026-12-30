package com.nep.yozora.user.service;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.AdminLoginRequest;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.EmailCodeLoginRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.dto.ResetPasswordRequest;
import com.nep.yozora.user.model.dto.SendEmailCodeRequest;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;

public interface AuthService {

    /**
     * 向公开认证场景（注册、登录、重置密码）发送邮箱验证码
     */
    void sendPublicEmailCode(SendEmailCodeRequest request);

    /**
     * 普通用户凭邮箱验证码注册并初始化资料与登录会话
     */
    AuthTokenVO registerUser(RegisterRequest request, ClientMetadata client);

    /**
     * 普通用户凭账号（邮箱或用户名）与密码登录
     */
    AuthTokenVO loginUser(LoginRequest request, ClientMetadata client);

    /**
     * 普通用户凭已注册邮箱与一次性验证码免密登录
     */
    AuthTokenVO loginByEmailCode(EmailCodeLoginRequest request, ClientMetadata client);

    /**
     * 管理员凭用户名与密码登录管理端
     */
    AuthTokenVO loginAdmin(AdminLoginRequest request, ClientMetadata client);

    /**
     * 校验刷新令牌并轮换签发新的认证令牌对
     */
    AuthTokenVO refresh(String refreshToken, AccountType expectedType, ClientMetadata client);

    /**
     * 普通用户凭邮箱验证码重置密码并全量吊销活跃会话
     */
    void resetPassword(ResetPasswordRequest request);

    /**
     * 修改或首次设置账号密码并吊销所有活跃会话
     */
    void changePassword(Long accountId, Long sessionId, AccountType expectedType, ChangePasswordRequest request);

    /**
     * 获取当前登录账号信息
     */
    AuthAccountVO getCurrentAccount(Long accountId, AccountType expectedType);
}
