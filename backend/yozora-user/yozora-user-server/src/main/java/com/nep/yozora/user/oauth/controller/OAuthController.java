package com.nep.yozora.user.oauth.controller;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.config.properties.OAuthProperties;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.dto.OAuthAuthorizeRequest;
import com.nep.yozora.user.oauth.model.dto.OAuthExchangeRequest;
import com.nep.yozora.user.oauth.model.vo.OAuthAuthorizeVO;
import com.nep.yozora.user.oauth.model.vo.OAuthLoginVO;
import com.nep.yozora.user.oauth.service.OAuthService;
import com.nep.yozora.user.oauth.support.OAuthPkceUtils;
import com.nep.yozora.user.security.AuthCookieHelper;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "第三方 OAuth 认证接口")
@Validated
@RestController
@RequestMapping("/api/v1/auth/oauth")
@RequiredArgsConstructor
public class OAuthController {
    private final OAuthService oauthService;
    private final OAuthProperties oauthProperties;
    private final AuthCookieHelper authCookieHelper;

    @Operation(summary = "查询已启用的第三方登录平台")
    @GetMapping("/providers")
    public ApiResponse<List<OAuthProvider>> listEnabledProviders() {
        return ApiResponse.success(oauthService.listEnabledProviders());
    }

    @Operation(summary = "发起第三方登录授权")
    @PostMapping("/{provider}/authorize")
    public ApiResponse<OAuthAuthorizeVO> authorizeLogin(
            @PathVariable String provider,
            @Valid @RequestBody(required = false) OAuthAuthorizeRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String redirect = request != null ? request.redirect() : null;
        // 复用浏览器有效期内已有防 CSRF 标识并续期，避免多标签页同时发起授权时后发请求覆盖前序 Cookie
        String existingNonce = authCookieHelper.readOAuthNonce(httpRequest);
        String browserNonce = StringUtils.hasText(existingNonce)
                ? existingNonce
                : OAuthPkceUtils.generateOpaqueToken();
        OAuthAuthorizeVO authorizeVO = oauthService.createLoginAuthorizeUrl(
                OAuthProvider.fromPath(provider), redirect, browserNonce);
        authCookieHelper.writeOAuthNonce(
                response, browserNonce, oauthProperties.stateTtl().plus(oauthProperties.ticketTtl()));
        return ApiResponse.success(authorizeVO);
    }

    @Operation(summary = "第三方 OAuth 授权回调（网关统一接回调并 302 跳转前端）")
    @GetMapping("/{provider}/callback")
    public ResponseEntity<Void> callback(
            @PathVariable String provider,
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error) {
        String targetUrl = oauthService.handleCallback(OAuthProvider.fromPath(provider), code, state, error);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(targetUrl)).build();
    }

    @Operation(summary = "使用一次性 OAuth 票据换取站内登录令牌")
    @PostMapping("/exchange")
    public ApiResponse<OAuthLoginVO> exchangeLoginTicket(
            @Valid @RequestBody OAuthExchangeRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String browserNonce = authCookieHelper.readOAuthNonce(httpRequest);
        OAuthLoginVO loginVO = oauthService.exchangeLoginTicket(
                request, browserNonce, AuthRequestUtils.extractClient(httpRequest));
        // 仅在凭据匹配且登录成功后清除防 CSRF Cookie，避免异常或失效回调误清其他标签页正在使用的凭据
        authCookieHelper.clearOAuthNonce(response);
        if (request.refreshTokenMode() == RefreshTokenMode.COOKIE) {
            authCookieHelper.writeRefreshToken(
                    response,
                    AccountType.USER,
                    loginVO.refreshToken(),
                    Duration.ofSeconds(loginVO.refreshExpiresIn()));
            return ApiResponse.success(loginVO.hideRT());
        }
        return ApiResponse.success(loginVO);
    }
}
