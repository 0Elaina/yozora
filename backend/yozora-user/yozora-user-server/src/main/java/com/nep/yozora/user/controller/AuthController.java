package com.nep.yozora.user.controller;

import java.time.Duration;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.model.dto.EmailCodeLoginRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RefreshTokenRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.dto.ResetPasswordRequest;
import com.nep.yozora.user.model.dto.SendEmailCodeRequest;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.model.vo.AuthSessionVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.security.AuthCookieHelper;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Tag(name = "认证接口")
@Validated
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    private final AuthSessionService authSessionService;
    private final AuthCookieHelper authCookieHelper;

    @Operation(summary = "发送邮箱验证码（注册/登录/重置密码）")
    @PostMapping("/email-codes")
    public ApiResponse<Void> sendEmailCode(@Valid @RequestBody SendEmailCodeRequest request) {
        authService.sendPublicEmailCode(request);
        return ApiResponse.success();
    }

    @Operation(summary = "普通用户邮箱注册")
    @PostMapping("/register")
    public ApiResponse<AuthTokenVO> register(@Valid @RequestBody RegisterRequest registerRequest,
            HttpServletRequest request, HttpServletResponse response) {
        AuthTokenVO tokens = authService.registerUser(registerRequest, AuthRequestUtils.extractClient(request));
        return respondWithTokens(tokens, registerRequest.refreshTokenMode(), response);
    }

    @Operation(summary = "普通用户账号密码登录（支持邮箱或用户名）")
    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request,
            HttpServletResponse response) {
        AuthTokenVO tokens = authService.loginUser(loginRequest, AuthRequestUtils.extractClient(request));
        return respondWithTokens(tokens, loginRequest.refreshTokenMode(), response);
    }

    @Operation(summary = "普通用户邮箱验证码登录")
    @PostMapping("/login/email-code")
    public ApiResponse<AuthTokenVO> loginByEmailCode(@Valid @RequestBody EmailCodeLoginRequest loginRequest,
            HttpServletRequest request, HttpServletResponse response) {
        AuthTokenVO tokens = authService.loginByEmailCode(loginRequest, AuthRequestUtils.extractClient(request));
        return respondWithTokens(tokens, loginRequest.refreshTokenMode(), response);
    }

    @Operation(summary = "忘记密码邮箱验证码重置")
    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest resetRequest,
            HttpServletResponse response) {
        authService.resetPassword(resetRequest);
        authCookieHelper.clearRefreshToken(response, AccountType.USER);
        return ApiResponse.success();
    }

    @Operation(summary = "刷新访问令牌")
    @PostMapping(value = "/refresh", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<AuthTokenVO> refresh(@Valid @RequestBody RefreshTokenRequest refreshRequest,
            HttpServletRequest request, HttpServletResponse response) {
        if (refreshRequest.refreshTokenMode() == RefreshTokenMode.JSON) {
            if (!StringUtils.hasText(refreshRequest.refreshToken())) {
                throw new BusinessException(ApiCode.BAD_REQUEST, "刷新令牌不能为空");
            }
            return ApiResponse.success(
                    authService.refresh(refreshRequest.refreshToken(), AccountType.USER,
                            AuthRequestUtils.extractClient(request)));
        }

        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.USER);
        if (!StringUtils.hasText(refreshToken)) {
            authCookieHelper.clearRefreshToken(response, AccountType.USER);
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        AuthTokenVO tokens;
        try {
            tokens = authService.refresh(refreshToken, AccountType.USER, AuthRequestUtils.extractClient(request));
        } catch (BusinessException ex) {
            HttpStatus status = ex.getApiCode().httpStatus();
            if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
                authCookieHelper.clearRefreshToken(response, AccountType.USER);
            }
            throw ex;
        }

        authCookieHelper.writeRefreshToken(
                response,
                AccountType.USER,
                tokens.refreshToken(),
                Duration.ofSeconds(tokens.refreshExpiresIn()));
        return ApiResponse.success(tokens.hideRT());
    }

    @Operation(summary = "退出当前登录会话")
    @PostMapping(value = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest refreshRequest, HttpServletRequest request,
            HttpServletResponse response) {
        if (refreshRequest.refreshTokenMode() == RefreshTokenMode.JSON) {
            authSessionService.logoutByRefreshToken(refreshRequest.refreshToken(), AccountType.USER);
            return ApiResponse.success();
        }

        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.USER);
        authSessionService.logoutByRefreshToken(refreshToken, AccountType.USER);
        authCookieHelper.clearRefreshToken(response, AccountType.USER);
        return ApiResponse.success();
    }

    @Operation(summary = "查询当前用户的活跃登录会话")
    @GetMapping("/sessions")
    public ApiResponse<List<AuthSessionVO>> listSessions(HttpServletRequest request) {
        AuthAccount currentUser = AuthContext.requireUser();
        return ApiResponse.success(
                authSessionService.listActiveSessions(currentUser, AuthRequestUtils.parseCurrentSessionId(request)));
    }

    @Operation(summary = "吊销本人指定登录会话")
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> revokeSession(@PathVariable @Positive(message = "会话 ID 必须大于 0") Long sessionId,
            HttpServletRequest request, HttpServletResponse response) {
        authSessionService.revokeOwnedSession(AuthContext.requireUser(), sessionId);
        if (sessionId.equals(AuthRequestUtils.parseCurrentSessionId(request))) {
            authCookieHelper.clearRefreshToken(response, AccountType.USER);
        }
        return ApiResponse.success();
    }

    private ApiResponse<AuthTokenVO> respondWithTokens(
            AuthTokenVO tokens, RefreshTokenMode mode, HttpServletResponse response) {
        if (mode == RefreshTokenMode.COOKIE) {
            authCookieHelper.writeRefreshToken(
                    response,
                    AccountType.USER,
                    tokens.refreshToken(),
                    Duration.ofSeconds(tokens.refreshExpiresIn()));
            return ApiResponse.success(tokens.hideRT());
        }
        return ApiResponse.success(tokens);
    }
}
