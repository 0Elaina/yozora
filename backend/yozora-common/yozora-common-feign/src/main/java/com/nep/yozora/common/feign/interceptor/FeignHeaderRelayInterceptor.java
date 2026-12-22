package com.nep.yozora.common.feign.interceptor;

import org.slf4j.MDC;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.properties.InternalAuthProperties;

import feign.RequestTemplate;

/**
 * Feign 请求头透传拦截器
 * 负责将链路追踪标识、当前认证账号信息及内部接口共享密钥透传至下游服务
 */
public class FeignHeaderRelayInterceptor implements feign.RequestInterceptor {

    private static final String INTERNAL_PATH_ROOT = "/internal";
    private static final String INTERNAL_PATH_PREFIX = "/internal/";

    private final InternalAuthProperties internalAuthProperties;

    public FeignHeaderRelayInterceptor(InternalAuthProperties internalAuthProperties) {
        this.internalAuthProperties = internalAuthProperties;
    }

    /**
     * 拦截 Feign 请求并注入透传请求头
     *
     * @param template Feign 请求模板
     */
    @Override
    public void apply(RequestTemplate template) {
        // 透传链路追踪请求 ID
        String requestId = MDC.get(TraceHeaders.MDC_KEY);
        if (StringUtils.hasText(requestId)) {
            template.removeHeader(TraceHeaders.REQUEST_ID);
            template.header(TraceHeaders.REQUEST_ID, requestId);
        }

        // 清理原有认证与内部鉴权请求头，避免伪造或残留
        template.removeHeader(AuthHeaders.ACCOUNT_ID);
        template.removeHeader(AuthHeaders.ACCOUNT_TYPE);
        template.removeHeader(AuthHeaders.ACCOUNT_ROLE);
        template.removeHeader(AuthHeaders.INTERNAL_TOKEN);

        // 仅对内部接口路径注入服务间共享密钥，避免向非内部端点泄露
        String path = template.path();
        if (internalAuthProperties != null
                && internalAuthProperties.isConfigured()
                && (INTERNAL_PATH_ROOT.equals(path) || (path != null && path.startsWith(INTERNAL_PATH_PREFIX)))) {
            template.header(AuthHeaders.INTERNAL_TOKEN, internalAuthProperties.token());
        }

        // 注入当前上下文中的认证账号信息
        AuthAccount account = AuthContext.currentAccount();
        if (account != null) {
            template.header(AuthHeaders.ACCOUNT_ID, String.valueOf(account.accountId()));
            template.header(AuthHeaders.ACCOUNT_TYPE, account.accountType().name());
            if (StringUtils.hasText(account.role())) {
                template.header(AuthHeaders.ACCOUNT_ROLE, account.role());
            }
        }
    }

}