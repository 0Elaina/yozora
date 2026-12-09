package com.nep.yozora.user.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.model.dto.ChangePasswordRequest;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RefreshTokenRequest;
import com.nep.yozora.user.model.vo.AuthAccountVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "管理端认证接口")
@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
public class AdminAuthController {
    private final AuthService authService;
    private final AuthSessionService authSessionService;

    /**
     * 管理员登录并签发认证令牌
     *
     * @param loginRequest 登录请求参数
     * @param request      HTTP 请求对象
     * @return 包含访问令牌与刷新令牌的统一响应
     */
    @Operation(summary = "管理员登录")
    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        // 限定管理员账户类型并执行登录认证
        return ApiResponse.success(
                authService.login(loginRequest, AccountType.ADMIN, AuthRequestUtils.extractClient(request)));
    }

    /**
     * 使用刷新令牌轮换签发新的管理员认证令牌对
     *
     * @param refreshRequest 刷新令牌请求参数
     * @param request        HTTP 请求对象
     * @return 包含新访问令牌与新刷新令牌的统一响应
     */
    @Operation(summary = "刷新管理员访问令牌")
    @PostMapping("/refresh")
    public ApiResponse<AuthTokenVO> refresh(@Valid @RequestBody RefreshTokenRequest refreshRequest,
            HttpServletRequest request) {
        // 校验管理员刷新令牌并执行会话轮换
        return ApiResponse.success(
                authService.refresh(refreshRequest, AccountType.ADMIN, AuthRequestUtils.extractClient(request)));
    }

    /**
     * 管理员退出当前登录会话并吊销对应刷新令牌
     *
     * @param refreshRequest 刷新令牌请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "管理员退出登录")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest refreshRequest) {
        // 按刷新令牌注销对应管理员会话
        authSessionService.logoutByRefreshToken(refreshRequest.refreshToken(), AccountType.ADMIN);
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
     * @param request 修改密码请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "修改当前管理员密码")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(AuthContext.requireAdmin().accountId(), AccountType.ADMIN, request);
        return ApiResponse.success();
    }
}