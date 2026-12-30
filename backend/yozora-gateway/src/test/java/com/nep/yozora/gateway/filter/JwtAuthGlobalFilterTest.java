package com.nep.yozora.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.jwt.JwtTokenCodec;
import com.nep.yozora.common.jwt.model.JwtAccessPayload;

import reactor.core.publisher.Mono;

class JwtAuthGlobalFilterTest {

    private JwtTokenCodec jwtTokenCodec;
    private JwtAuthGlobalFilter filter;

    @BeforeEach
    void setUp() {
        jwtTokenCodec = mock(JwtTokenCodec.class);
        filter = new JwtAuthGlobalFilter(jwtTokenCodec);
    }

    @Test
    void filterBlocksPercentEncodedAdminPathWithoutToken() {
        MockServerHttpRequest request = MockServerHttpRequest
                .method(HttpMethod.POST, URI.create("/api/v1/%61dmin/search/animes/reindex"))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        assertThatThrownBy(() -> filter.filter(exchange, chain).block())
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.UNAUTHORIZED);
        verify(chain, never()).filter(any());
    }

    @Test
    void filterBlocksMatrixParameterAdminPathForNormalUser() {
        when(jwtTokenCodec.verifyAccessToken("user-token"))
                .thenReturn(new JwtAccessPayload(
                        new AuthAccount(1001L, AccountType.USER, "USER"), 9001L));

        MockServerHttpRequest request = MockServerHttpRequest
                .get("/api/v1/admin;v=1/search/animes/status")
                .header(HttpHeaders.AUTHORIZATION, "Bearer user-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        GatewayFilterChain chain = mock(GatewayFilterChain.class);

        assertThatThrownBy(() -> filter.filter(exchange, chain).block())
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);
        verify(chain, never()).filter(any());
    }

    @Test
    void filterAllowsAdminTokenAndForwardsTrustedHeaders() {
        when(jwtTokenCodec.verifyAccessToken("admin-token"))
                .thenReturn(new JwtAccessPayload(
                        new AuthAccount(2001L, AccountType.ADMIN, "SUPER_ADMIN"), 9002L));

        MockServerHttpRequest request = MockServerHttpRequest
                .post("/api/v1/admin/search/animes/reindex")
                .header(HttpHeaders.AUTHORIZATION, "Bearer admin-token")
                .header(AuthHeaders.ACCOUNT_ID, "spoofed")
                .header(AuthHeaders.INTERNAL_TOKEN, "spoofed-internal-secret")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        final ServerWebExchange[] forwarded = new ServerWebExchange[1];
        GatewayFilterChain chain = mutated -> {
            forwarded[0] = mutated;
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(forwarded[0]).isNotNull();
        assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.ACCOUNT_ID)).isEqualTo("2001");
        assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.ACCOUNT_TYPE)).isEqualTo("ADMIN");
        assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.ACCOUNT_ROLE)).isEqualTo("SUPER_ADMIN");
        assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.INTERNAL_TOKEN)).isNull();
    }

    @Test
    void filterAllowsPublicEmailAuthPathsAndStripsSpoofedHeaders() {
        for (String path : new String[] {
                "/api/v1/auth/email-codes",
                "/api/v1/auth/login/email-code",
                "/api/v1/auth/password/reset",
                "/api/v1/auth/oauth/providers",
                "/api/v1/auth/oauth/github/authorize",
                "/api/v1/auth/oauth/google/callback",
                "/api/v1/auth/oauth/exchange" }) {
            MockServerHttpRequest request = MockServerHttpRequest
                    .post(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                    .header(AuthHeaders.ACCOUNT_ID, "999")
                    .header(AuthHeaders.INTERNAL_TOKEN, "spoofed")
                    .build();
            MockServerWebExchange exchange = MockServerWebExchange.from(request);

            final ServerWebExchange[] forwarded = new ServerWebExchange[1];
            GatewayFilterChain chain = mutated -> {
                forwarded[0] = mutated;
                return Mono.empty();
            };

            filter.filter(exchange, chain).block();

            assertThat(forwarded[0]).isNotNull();
            assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.ACCOUNT_ID)).isNull();
            assertThat(forwarded[0].getRequest().getHeaders().getFirst(AuthHeaders.INTERNAL_TOKEN)).isNull();
        }
        verify(jwtTokenCodec, never()).verifyAccessToken(any());
    }
}
