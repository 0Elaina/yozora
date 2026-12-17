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
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RefreshTokenRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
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

    /**
     * 普通用户注册并签发认证令牌
     *
     * @param registerRequest 注册请求参数
     * @param request         HTTP请求对象
     * @param response        HTTP响应对象
     * @return 包含认证令牌信息的统一响应
     */
    @Operation(summary = "普通用户注册")
    @PostMapping("/register")
    public ApiResponse<AuthTokenVO> register(@Valid @RequestBody RegisterRequest registerRequest,
            HttpServletRequest request, HttpServletResponse response) {
        // 执行用户注册并签发初始令牌对
        AuthTokenVO tokens = authService.registerUser(registerRequest, AuthRequestUtils.extractClient(request));

        // Cookie模式下将刷新令牌写入响应Cookie并隐藏响应体中的刷新令牌
        if (registerRequest.refreshTokenMode() == RefreshTokenMode.COOKIE) {
            authCookieHelper.writeRefreshToken(
                    response,
                    AccountType.USER,
                    tokens.refreshToken(),
                    Duration.ofSeconds(tokens.refreshExpiresIn()));
            return ApiResponse.success(tokens.hideRT());
        }
        return ApiResponse.success(tokens);
    }

    /**
     * 普通用户登录并签发认证令牌
     *
     * @param loginRequest 登录请求参数
     * @param request      HTTP请求对象
     * @param response     HTTP响应对象
     * @return 包含认证令牌信息的统一响应
     */
    @Operation(summary = "普通用户登录")
    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request,
            HttpServletResponse response) {
        // 校验凭证并签发登录令牌对
        AuthTokenVO tokens = authService.login(loginRequest, AccountType.USER, AuthRequestUtils.extractClient(request));
        // Cookie模式下将刷新令牌写入响应Cookie并隐藏响应体中的刷新令牌
        if (loginRequest.refreshTokenMode() == RefreshTokenMode.COOKIE) {
            authCookieHelper.writeRefreshToken(
                    response,
                    AccountType.USER,
                    tokens.refreshToken(),
                    Duration.ofSeconds(tokens.refreshExpiresIn()));
            return ApiResponse.success(tokens.hideRT());
        }
        return ApiResponse.success(tokens);
    }

    /**
     * 使用刷新令牌轮换签发新的认证令牌对
     *
     * @param refreshRequest 刷新令牌请求参数
     * @param request        HTTP请求对象
     * @param response       HTTP响应对象
     * @return 包含新认证令牌的统一响应
     */
    @Operation(summary = "刷新访问令牌")
    @PostMapping(value = "/refresh", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<AuthTokenVO> refresh(@Valid @RequestBody RefreshTokenRequest refreshRequest,
            HttpServletRequest request, HttpServletResponse response) {
        // JSON模式下直接校验请求体中的刷新令牌并轮换返回完整令牌对
        if (refreshRequest.refreshTokenMode() == RefreshTokenMode.JSON) {
            if (!StringUtils.hasText(refreshRequest.refreshToken())) {
                throw new BusinessException(ApiCode.BAD_REQUEST, "刷新令牌不能为空");
            }
            return ApiResponse.success(
                    authService.refresh(refreshRequest.refreshToken(), AccountType.USER,
                            AuthRequestUtils.extractClient(request)));
        }

        // Cookie模式下读取刷新令牌，缺失时清除Cookie并抛出异常
        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.USER);
        if (!StringUtils.hasText(refreshToken)) {
            authCookieHelper.clearRefreshToken(response, AccountType.USER);
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        // 执行令牌轮换，鉴权失败或被禁止时同步清除客户端Cookie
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

        // 将轮换后的新刷新令牌回写Cookie并隐藏响应体中的刷新令牌
        authCookieHelper.writeRefreshToken(
                response,
                AccountType.USER,
                tokens.refreshToken(),
                Duration.ofSeconds(tokens.refreshExpiresIn()));
        return ApiResponse.success(tokens.hideRT());
    }

    /**
     * 退出当前登录会话并吊销对应刷新令牌
     *
     * @param refreshRequest 刷新令牌请求参数
     * @param request        HTTP请求对象
     * @param response       HTTP响应对象
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "退出当前登录会话")
    @PostMapping(value = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest refreshRequest, HttpServletRequest request,
            HttpServletResponse response) {
        // JSON模式下按请求体中的刷新令牌吊销会话
        if (refreshRequest.refreshTokenMode() == RefreshTokenMode.JSON) {
            authSessionService.logoutByRefreshToken(refreshRequest.refreshToken(), AccountType.USER);
            return ApiResponse.success();
        }

        // 读取Cookie中的刷新令牌执行吊销并清除客户端Cookie
        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.USER);
        authSessionService.logoutByRefreshToken(refreshToken, AccountType.USER);
        authCookieHelper.clearRefreshToken(response, AccountType.USER);
        return ApiResponse.success();
    }

    /**
     * 查询当前登录用户的活跃会话列表
     *
     * @param request HTTP请求对象
     * @return 当前用户的活跃会话视图列表响应
     */
    @Operation(summary = "查询当前用户的活跃登录会话")
    @GetMapping("/sessions")
    public ApiResponse<List<AuthSessionVO>> listSessions(HttpServletRequest request) {
        // 获取当前认证用户并结合请求中的会话ID查询活跃会话
        AuthAccount currentUser = AuthContext.requireUser();
        return ApiResponse.success(
                authSessionService.listActiveSessions(currentUser, AuthRequestUtils.parseCurrentSessionId(request)));
    }

    /**
     * 吊销当前用户本人名下的指定登录会话
     *
     * @param sessionId 待吊销的会话主键
     * @param request   HTTP请求对象
     * @param response  HTTP响应对象
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "吊销本人指定登录会话")
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> revokeSession(@PathVariable @Positive(message = "会话 ID 必须大于 0") Long sessionId,
            HttpServletRequest request, HttpServletResponse response) {
        // 校验会话归属当前用户并执行吊销
        authSessionService.revokeOwnedSession(AuthContext.requireUser(), sessionId);
        // 若吊销的是当前所在会话则同步清除刷新令牌Cookie
        if (sessionId.equals(AuthRequestUtils.parseCurrentSessionId(request))) {
            authCookieHelper.clearRefreshToken(response, AccountType.USER);
        }
        return ApiResponse.success();
    }
}