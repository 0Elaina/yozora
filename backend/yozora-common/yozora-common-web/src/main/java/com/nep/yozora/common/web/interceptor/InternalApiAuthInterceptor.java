package com.nep.yozora.common.web.interceptor;

import org.springframework.web.servlet.HandlerInterceptor;

import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.properties.InternalAuthProperties;
import com.nep.yozora.common.core.response.ApiCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 内部 RPC 接口共享密钥校验拦截器，默认拦截 /internal/** 路径并按 fail-closed 策略鉴权
 */
@Slf4j
@RequiredArgsConstructor
public class InternalApiAuthInterceptor implements HandlerInterceptor {

    private final InternalAuthProperties internalAuthProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!internalAuthProperties.isConfigured()) {
            log.error("内部接口鉴权密钥未配置，拒绝访问: method={}, uri={}",
                    request.getMethod(), request.getRequestURI());
            throw new BusinessException(ApiCode.FORBIDDEN, "内部接口鉴权未配置");
        }
        String providedToken = request.getHeader(AuthHeaders.INTERNAL_TOKEN);
        if (!internalAuthProperties.matches(providedToken)) {
            log.warn("内部接口鉴权失败: method={}, uri={}, remoteAddr={}",
                    request.getMethod(), request.getRequestURI(), request.getRemoteAddr());
            throw new BusinessException(ApiCode.FORBIDDEN, "禁止访问内部接口");
        }
        return true;
    }
}
