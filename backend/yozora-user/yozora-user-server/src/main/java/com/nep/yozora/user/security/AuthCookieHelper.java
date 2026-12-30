package com.nep.yozora.user.security;

import java.time.Duration;
import java.util.Objects;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.WebUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.config.properties.AuthProperties;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class AuthCookieHelper {
    private static final String OAUTH_NONCE_COOKIE_NAME = "yozora_oauth_nonce";
    private static final String OAUTH_NONCE_COOKIE_PATH = "/api/v1/auth/oauth";

    private final AuthProperties authProperties;

    /**
     * 从HTTP请求中读取指定账号类型对应的刷新令牌Cookie值
     *
     * @param request     HTTP请求对象
     * @param accountType 账号类型
     * @return 去除首尾空白后的刷新令牌字符串，未找到或为空时返回null
     */
    public String readRefreshToken(HttpServletRequest request, AccountType accountType) {
        // 按账号类型解析对应的Cookie端点配置
        AuthProperties.RefreshCookie.Endpoint endpoint = resolveEndpoint(accountType);

        // 根据Cookie名称从请求中提取对应Cookie
        Cookie cookie = WebUtils.getCookie(request, endpoint.name());
        // Cookie不存在或内容为空白时返回null
        if (cookie == null || !StringUtils.hasText(cookie.getValue())) {
            return null;
        }

        // 返回去除首尾空白后的刷新令牌值
        return cookie.getValue().strip();
    }

    /**
     * 将刷新令牌写入HTTP响应的Cookie头中
     *
     * @param response     HTTP响应对象
     * @param accountType  账号类型
     * @param refreshToken 刷新令牌字符串
     * @param maxAge       Cookie最大存活时间
     */
    public void writeRefreshToken(HttpServletResponse response, AccountType accountType, String refreshToken,
            Duration maxAge) {
        // 校验刷新令牌非空白
        if (!StringUtils.hasText(refreshToken)) {
            throw new IllegalArgumentException("刷新令牌不能为空");
        }
        // 校验Cookie有效期必须为正数
        if (maxAge == null || !maxAge.isPositive()) {
            throw new IllegalArgumentException("Cookie 有效期必须大于 0");
        }

        // 构建刷新令牌对应的响应Cookie
        ResponseCookie cookie = buildRefreshCookie(accountType, refreshToken.strip(), maxAge);
        // 将Cookie写入响应头
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * 清除HTTP响应中指定账号类型对应的刷新令牌Cookie
     *
     * @param response    HTTP响应对象
     * @param accountType 账号类型
     */
    public void clearRefreshToken(HttpServletResponse response, AccountType accountType) {
        // 构建空值且立即过期的Cookie用于覆盖清除
        ResponseCookie cookie = buildRefreshCookie(accountType, "", Duration.ZERO);
        // 将清除指令写入响应头
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * 读取公开 OAuth 登录发起浏览器绑定的短期一次性 Cookie 凭证
     */
    public String readOAuthNonce(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, OAUTH_NONCE_COOKIE_NAME);
        if (cookie == null || !StringUtils.hasText(cookie.getValue())) {
            return null;
        }
        return cookie.getValue().strip();
    }

    /**
     * 写入公开 OAuth 登录浏览器绑定 Cookie（防 Login CSRF）
     */
    public void writeOAuthNonce(HttpServletResponse response, String nonce, Duration maxAge) {
        if (!StringUtils.hasText(nonce)) {
            throw new IllegalArgumentException("OAuth 浏览器绑定凭证不能为空");
        }
        if (maxAge == null || !maxAge.isPositive()) {
            throw new IllegalArgumentException("Cookie 有效期必须大于 0");
        }
        ResponseCookie cookie = buildOAuthNonceCookie(nonce.strip(), maxAge);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * 清除公开 OAuth 登录浏览器绑定 Cookie
     */
    public void clearOAuthNonce(HttpServletResponse response) {
        ResponseCookie cookie = buildOAuthNonceCookie("", Duration.ZERO);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private ResponseCookie buildOAuthNonceCookie(String value, Duration maxAge) {
        AuthProperties.RefreshCookie cookieProps = authProperties.refreshCookie();
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(OAUTH_NONCE_COOKIE_NAME, value)
                .httpOnly(true)
                .secure(cookieProps.secure())
                .path(OAUTH_NONCE_COOKIE_PATH)
                .sameSite(cookieProps.sameSite())
                .maxAge(maxAge);
        if (StringUtils.hasText(cookieProps.domain())) {
            builder.domain(cookieProps.domain().strip());
        }
        return builder.build();
    }

    /**
     * 构建刷新令牌对应的响应Cookie
     *
     * @param accountType 账号类型
     * @param value       Cookie值
     * @param maxAge      Cookie最大存活时间
     * @return 构建完成的响应Cookie对象
     */
    private ResponseCookie buildRefreshCookie(AccountType accountType, String value, Duration maxAge) {
        // 获取刷新令牌Cookie的全局配置
        AuthProperties.RefreshCookie cookieProps = authProperties.refreshCookie();
        // 按账号类型解析对应的端点Cookie配置
        AuthProperties.RefreshCookie.Endpoint endpoint = resolveEndpoint(accountType);

        // 初始化Cookie构建器并设置安全与路径属性
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(endpoint.name(), value)
                .httpOnly(true)
                .secure(cookieProps.secure())
                .path(endpoint.path())
                .sameSite(cookieProps.sameSite())
                .maxAge(maxAge);

        // 配置了域名时补充Cookie所属域
        if (StringUtils.hasText(cookieProps.domain())) {
            builder.domain(cookieProps.domain().strip());
        }
        // 生成并返回最终的响应Cookie
        return builder.build();
    }

    /**
     * 根据账号类型解析对应的刷新令牌Cookie端点配置
     *
     * @param accountType 账号类型
     * @return 对应账号类型的Cookie端点配置
     */
    private AuthProperties.RefreshCookie.Endpoint resolveEndpoint(AccountType accountType) {
        // 校验账号类型非空
        Objects.requireNonNull(accountType, "账号类型不能为空");
        // 按账号类型路由至普通用户或管理员端点配置
        return switch (accountType) {
            case USER -> authProperties.refreshCookie().user();
            case ADMIN -> authProperties.refreshCookie().admin();
        };
    }
}
