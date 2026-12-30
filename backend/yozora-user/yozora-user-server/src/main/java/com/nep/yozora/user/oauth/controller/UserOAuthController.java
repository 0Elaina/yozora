package com.nep.yozora.user.oauth.controller;

import java.util.List;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.oauth.model.OAuthProvider;
import com.nep.yozora.user.oauth.model.dto.OAuthBindAuthorizeRequest;
import com.nep.yozora.user.oauth.model.dto.OAuthCompleteBindRequest;
import com.nep.yozora.user.oauth.model.vo.OAuthAuthorizeVO;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;
import com.nep.yozora.user.oauth.service.OAuthService;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "个人中心第三方账号绑定接口")
@Validated
@RestController
@RequestMapping("/api/v1/users/me/oauth")
@RequiredArgsConstructor
public class UserOAuthController {
    private final OAuthService oauthService;

    @Operation(summary = "查询当前用户已绑定的第三方账号")
    @GetMapping
    public ApiResponse<List<OAuthIdentityVO>> listMyIdentities() {
        return ApiResponse.success(oauthService.listUserIdentities(AuthContext.requireUser().accountId()));
    }

    @Operation(summary = "发起绑定第三方账号授权")
    @PostMapping("/{provider}/authorize")
    public ApiResponse<OAuthAuthorizeVO> authorizeBind(
            @PathVariable String provider,
            @Valid @RequestBody(required = false) OAuthBindAuthorizeRequest request,
            HttpServletRequest httpRequest) {
        String currentPassword = request != null ? request.currentPassword() : null;
        return ApiResponse.success(oauthService.createBindAuthorizeUrl(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                OAuthProvider.fromPath(provider),
                currentPassword));
    }

    @Operation(summary = "使用一次性票据完成第三方账号绑定")
    @PostMapping("/complete")
    public ApiResponse<OAuthIdentityVO> completeBind(
            @Valid @RequestBody OAuthCompleteBindRequest request, HttpServletRequest httpRequest) {
        return ApiResponse.success(oauthService.completeBindTicket(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                request));
    }

    @Operation(summary = "解绑指定第三方账号")
    @DeleteMapping("/{provider}")
    public ApiResponse<Void> unbind(@PathVariable String provider, HttpServletRequest httpRequest) {
        oauthService.unbind(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                OAuthProvider.fromPath(provider));
        return ApiResponse.success();
    }
}
