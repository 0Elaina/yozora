package com.nep.yozora.user.controller;

import java.time.Duration;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.model.dto.AdminLoginRequest;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.enums.RefreshTokenMode;
import com.nep.yozora.user.model.vo.AuthAccountVO;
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
import lombok.RequiredArgsConstructor;

@Tag(name = "管理端认证接口")
@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {
    private final AuthService authService;
    private final AuthSessionService authSessionService;
    private final AuthCookieHelper authCookieHelper;

    /**
     * 管理员登录并签发认证令牌（强制使用 Cookie 承载刷新令牌）
     *
     * @param loginRequest 登录请求参数
     * @param request      HTTP 请求对象
     * @param response     HTTP 响应对象
     * @return 包含访问令牌与账号信息的统一响应
     */
    @Operation(summary = "管理员登录")
    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody AdminLoginRequest loginRequest, HttpServletRequest request,
            HttpServletResponse response) {
        // 管理端强制仅允许 Cookie 模式
        if (loginRequest.refreshTokenMode() != RefreshTokenMode.COOKIE) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "管理端仅支持 Cookie 刷新令牌模式");
        }
        AuthTokenVO tokens = authService.loginAdmin(loginRequest, AuthRequestUtils.extractClient(request));
        authCookieHelper.writeRefreshToken(
                response,
                AccountType.ADMIN,
                tokens.refreshToken(),
                Duration.ofSeconds(tokens.refreshExpiresIn()));
        return ApiResponse.success(tokens.hideRT());
    }

    /**
     * 使用 Cookie 中的刷新令牌轮换签发新的管理员认证令牌对
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @return 包含新访问令牌与账号信息的统一响应
     */
    @Operation(summary = "刷新管理员访问令牌")
    @PostMapping(value = "/refresh", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<AuthTokenVO> refresh(HttpServletRequest request, HttpServletResponse response) {
        // 读取管理端 Cookie 中的刷新令牌，缺失时清除 Cookie 并抛出异常
        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.ADMIN);
        if (!StringUtils.hasText(refreshToken)) {
            authCookieHelper.clearRefreshToken(response, AccountType.ADMIN);
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        // 执行令牌轮换，鉴权失败或账号受限时同步清除客户端 Cookie
        AuthTokenVO tokens;
        try {
            tokens = authService.refresh(refreshToken, AccountType.ADMIN, AuthRequestUtils.extractClient(request));
        } catch (BusinessException ex) {
            HttpStatus status = ex.getApiCode().httpStatus();
            if (status == HttpStatus.UNAUTHORIZED || status == HttpStatus.FORBIDDEN) {
                authCookieHelper.clearRefreshToken(response, AccountType.ADMIN);
            }
            throw ex;
        }

        authCookieHelper.writeRefreshToken(
                response,
                AccountType.ADMIN,
                tokens.refreshToken(),
                Duration.ofSeconds(tokens.refreshExpiresIn()));
        return ApiResponse.success(tokens.hideRT());
    }

    /**
     * 管理员退出当前登录会话并清除刷新令牌 Cookie
     *
     * @param request  HTTP 请求对象
     * @param response HTTP 响应对象
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "管理员退出登录")
    @PostMapping(value = "/logout", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        // 读取 Cookie 中的刷新令牌执行幂等吊销并清除客户端 Cookie
        String refreshToken = authCookieHelper.readRefreshToken(request, AccountType.ADMIN);
        authSessionService.logoutByRefreshToken(refreshToken, AccountType.ADMIN);
        authCookieHelper.clearRefreshToken(response, AccountType.ADMIN);
        return ApiResponse.success();
    }

    /**
     * 查询当前登录管理员基础信息
     *
     * @return 当前管理员基础摘要视图响应
     */
    @Operation(summary = "查询当前管理员信息")
    @GetMapping("/me")
    public ApiResponse<AuthAccountVO> getCurrentAdmin() {
        return ApiResponse.success(
                authService.getCurrentAccount(AuthContext.requireAdmin().accountId(), AccountType.ADMIN));
    }

    /**
     * 修改当前登录管理员密码并全量吊销活跃会话
     *
     * @param request  修改密码请求参数
     * @param response HTTP 响应对象
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "修改当前管理员密码")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest, HttpServletResponse response) {
        authService.changePassword(
                AuthContext.requireAdmin().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                AccountType.ADMIN,
                request);
        authCookieHelper.clearRefreshToken(response, AccountType.ADMIN);
        return ApiResponse.success();
    }
}