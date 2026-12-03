package com.nep.yozora.common.web.interceptor;

import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.context.AuthHeaders;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class AuthContextInterceptor implements HandlerInterceptor {

    /**
     * 请求处理前解析请求头并初始化认证上下文
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  目标处理器
     * @return 始终返回 true 以放行请求
     * @throws Exception 处理异常
     */
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 清理残留上下文
        AuthContext.clear();

        // 提取认证请求头
        String accountIdHeader = request.getHeader(AuthHeaders.ACCOUNT_ID);
        String accountTypeHeader = request.getHeader(AuthHeaders.ACCOUNT_TYPE);
        String rolesHeader = request.getHeader(AuthHeaders.ACCOUNT_ROLES);

        // 游客或公开接口直接放行
        if (!StringUtils.hasText(accountIdHeader) && !StringUtils.hasText(accountTypeHeader)) {
            return true;
        }

        // 防御性校验残缺请求头（注：原代码此处重复判断了 accountTypeHeader）
        if (!StringUtils.hasText(accountIdHeader) || !StringUtils.hasText(accountTypeHeader)) {
            log.warn("[{} {}] Incomplete auth headers: accountId={}, accountType={}", request.getMethod(),
                    request.getRequestURI(), accountIdHeader, accountTypeHeader);
            return true;
        }

        // 解析并校验账号类型
        AccountType accountType = AccountType.fromHeader(accountTypeHeader);
        if (accountType == null) {
            log.warn("[{} {}] Invalid accountType header: {}", request.getMethod(), request.getRequestURI(),
                    accountTypeHeader);
            return true;
        }

        Long accountId;
        try {
            // 解析并校验账号 ID
            accountId = Long.valueOf(accountIdHeader.strip());
            if (accountId <= 0) {
                log.warn("[{} {}] Non-positive accountId header: {}", request.getMethod(), request.getRequestURI(),
                        accountIdHeader);
                return true;
            }
            // 解析角色集合并写入上下文
            Set<String> roles = AuthHeaders.parseRoles(rolesHeader);
            AuthContext.set(new AuthAccount(accountId, accountType, roles));
        } catch (NumberFormatException ex) {
            log.warn("[{} {}] Invalid accountId header: {}", request.getMethod(), request.getRequestURI(),
                    accountIdHeader);
            return true;
        }
        return HandlerInterceptor.super.preHandle(request, response, handler);
    }

    /**
     * 请求完成后清理当前线程的认证上下文，防止内存泄漏或线程复用污染
     *
     * @param request  当前 HTTP 请求
     * @param response 当前 HTTP 响应
     * @param handler  目标处理器
     * @param ex       请求处理过程中的异常
     * @throws Exception 清理异常
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            @Nullable Exception ex) throws Exception {
        // 清理线程上下文
        AuthContext.clear();
        HandlerInterceptor.super.afterCompletion(request, response, handler, ex);
    }

}