package com.nep.yozora.user.oauth.service;

import java.util.List;

import com.nep.yozora.user.model.ClientMetadata;
import com.nep.yozora.user.model.dto.SecurityReauthRequest;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.dto.OAuthCompleteBindRequest;
import com.nep.yozora.user.oauth.model.dto.OAuthExchangeRequest;
import com.nep.yozora.user.oauth.model.vo.OAuthAuthorizeVO;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;
import com.nep.yozora.user.oauth.model.vo.OAuthLoginVO;

/**
 * C 端第三方 OAuth 2.0 授权登录、注册与账号绑定解绑服务
 */
public interface OAuthService {

    /**
     * 获取当前已启用且配置完整的第三方登录平台列表
     */
    List<OAuthProvider> listEnabledProviders();

    /**
     * 发起公开 OAuth 登录授权并绑定浏览器一次性防 CSRF 凭证，返回第三方跳转 URL
     */
    OAuthAuthorizeVO createLoginAuthorizeUrl(OAuthProvider provider, String redirectPath, String browserNonce);

    /**
     * 已登录普通用户发起 OAuth 绑定授权（校验当前身份：有密码验密码，无密码验当前邮箱安全验证码），返回第三方跳转 URL
     */
    OAuthAuthorizeVO createBindAuthorizeUrl(
            Long userId, Long sessionId, OAuthProvider provider, SecurityReauthRequest reauthRequest);

    /**
     * 处理第三方 OAuth 回调：校验 state、换取第三方身份、写入一次性票据并返回前端回调跳址
     */
    String handleCallback(OAuthProvider provider, String code, String state, String providerError);

    /**
     * 使用一次性票据与浏览器防 CSRF 凭证完成 OAuth 登录或首次注册，并签发站内令牌
     */
    OAuthLoginVO exchangeLoginTicket(OAuthExchangeRequest request, String browserNonce, ClientMetadata client);

    /**
     * 查询指定普通用户已绑定的第三方账号列表
     */
    List<OAuthIdentityVO> listUserIdentities(Long userId);

    /**
     * 已登录用户使用一次性票据完成第三方账号绑定
     */
    OAuthIdentityVO completeBindTicket(Long userId, Long sessionId, OAuthCompleteBindRequest request);

    /**
     * 已登录用户解绑指定第三方平台（校验活跃会话、当前身份与防锁死护栏）
     */
    void unbind(Long userId, Long sessionId, OAuthProvider provider, SecurityReauthRequest reauthRequest);
}
