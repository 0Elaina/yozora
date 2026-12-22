package com.nep.yozora.common.feign.interceptor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.properties.InternalAuthProperties;

import feign.RequestTemplate;
import feign.Target;

class FeignHeaderRelayInterceptorTest {

    @AfterEach
    void tearDown() {
        AuthContext.clear();
        MDC.clear();
    }

    @Test
    void applyInjectsInternalTokenWhenTargetDeclaresInternalBasePath() {
        FeignHeaderRelayInterceptor interceptor = new FeignHeaderRelayInterceptor(
                new InternalAuthProperties("shared-internal-secret"));

        // 模拟真实 Spring Cloud OpenFeign：@FeignClient(path = "/internal/v1/files") + @PostMapping("/batch-claim")
        RequestTemplate targetBackedTemplate = new RequestTemplate();
        targetBackedTemplate.feignTarget(new Target.HardCodedTarget<>(
                Object.class, "yozora-file", "http://yozora-file/internal/v1/files"));
        targetBackedTemplate.uri("/batch-claim");

        interceptor.apply(targetBackedTemplate);

        assertThat(targetBackedTemplate.headers().get(AuthHeaders.INTERNAL_TOKEN))
                .containsExactly("shared-internal-secret");

        RequestTemplate externalTargetTemplate = new RequestTemplate();
        externalTargetTemplate.feignTarget(new Target.HardCodedTarget<>(
                Object.class, "external-api", "https://api.example.com/v1/animes"));
        externalTargetTemplate.uri("/list");
        externalTargetTemplate.header(AuthHeaders.INTERNAL_TOKEN, "spoofed");

        interceptor.apply(externalTargetTemplate);

        assertThat(externalTargetTemplate.headers()).doesNotContainKey(AuthHeaders.INTERNAL_TOKEN);
    }

    @Test
    void applyInjectsInternalTokenOnlyForInternalPathsAndRelaysAuthHeaders() {
        MDC.put(TraceHeaders.MDC_KEY, "req-12345");
        AuthContext.set(new AuthAccount(2001L, AccountType.ADMIN, "SUPER_ADMIN"));
        FeignHeaderRelayInterceptor interceptor = new FeignHeaderRelayInterceptor(
                new InternalAuthProperties("shared-internal-secret"));

        RequestTemplate internalTemplate = new RequestTemplate();
        internalTemplate.uri("/internal/v1/users/batch-query");
        internalTemplate.header(AuthHeaders.INTERNAL_TOKEN, "stale-token");
        interceptor.apply(internalTemplate);

        assertThat(internalTemplate.headers().get(AuthHeaders.INTERNAL_TOKEN))
                .containsExactly("shared-internal-secret");
        assertThat(internalTemplate.headers().get(TraceHeaders.REQUEST_ID)).containsExactly("req-12345");
        assertThat(internalTemplate.headers().get(AuthHeaders.ACCOUNT_ID)).containsExactly("2001");
        assertThat(internalTemplate.headers().get(AuthHeaders.ACCOUNT_TYPE)).containsExactly("ADMIN");
        assertThat(internalTemplate.headers().get(AuthHeaders.ACCOUNT_ROLE)).containsExactly("SUPER_ADMIN");

        RequestTemplate externalTemplate = new RequestTemplate();
        externalTemplate.uri("/api/v1/animes");
        externalTemplate.header(AuthHeaders.INTERNAL_TOKEN, "spoofed");
        interceptor.apply(externalTemplate);

        assertThat(externalTemplate.headers()).doesNotContainKey(AuthHeaders.INTERNAL_TOKEN);
    }

    @Test
    void applyDoesNotInjectInternalTokenWhenUnconfigured() {
        FeignHeaderRelayInterceptor interceptor = new FeignHeaderRelayInterceptor(new InternalAuthProperties(null));
        RequestTemplate template = new RequestTemplate();
        template.uri("/internal/v1/files/batch-query");
        template.header(AuthHeaders.INTERNAL_TOKEN, "spoofed");

        interceptor.apply(template);

        assertThat(template.headers()).doesNotContainKey(AuthHeaders.INTERNAL_TOKEN);
    }
}
