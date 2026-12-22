package com.nep.yozora.common.web.interceptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.properties.InternalAuthProperties;
import com.nep.yozora.common.core.response.ApiCode;

class InternalApiAuthInterceptorTest {

    @Test
    void preHandleAllowsValidInternalToken() {
        InternalApiAuthInterceptor interceptor = new InternalApiAuthInterceptor(
                new InternalAuthProperties("shared-internal-secret"));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/v1/users/batch-query");
        request.addHeader(AuthHeaders.INTERNAL_TOKEN, "shared-internal-secret");

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(allowed).isTrue();
    }

    @Test
    void preHandleRejectsMissingOrInvalidInternalToken() {
        InternalApiAuthInterceptor interceptor = new InternalApiAuthInterceptor(
                new InternalAuthProperties("shared-internal-secret"));
        MockHttpServletRequest missingTokenRequest = new MockHttpServletRequest("GET", "/internal/v1/users/1");
        MockHttpServletRequest wrongTokenRequest = new MockHttpServletRequest("GET", "/internal/v1/users/1");
        wrongTokenRequest.addHeader(AuthHeaders.INTERNAL_TOKEN, "wrong-secret");

        assertThatThrownBy(() -> interceptor.preHandle(missingTokenRequest, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);

        assertThatThrownBy(() -> interceptor.preHandle(wrongTokenRequest, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
    }

    @Test
    void preHandleFailsClosedWhenTokenUnconfigured() {
        InternalApiAuthInterceptor interceptor = new InternalApiAuthInterceptor(new InternalAuthProperties(" "));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/internal/v1/animes/1");
        request.addHeader(AuthHeaders.INTERNAL_TOKEN, "anything");

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
    }
}
