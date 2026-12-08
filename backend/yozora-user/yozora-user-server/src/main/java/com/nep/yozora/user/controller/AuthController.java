package com.nep.yozora.user.controller;

import java.util.List;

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
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.user.model.dto.LoginRequest;
import com.nep.yozora.user.model.dto.RefreshTokenRequest;
import com.nep.yozora.user.model.dto.RegisterRequest;
import com.nep.yozora.user.model.vo.AuthSessionVO;
import com.nep.yozora.user.model.vo.AuthTokenVO;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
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

    /**
     * 普通用户注册并签发认证令牌
     *
     * @param registerRequest 注册请求参数
     * @param request         HTTP 请求对象
     * @return 包含访问令牌与刷新令牌的统一响应
     */
    @Operation(summary = "普通用户注册")
    @PostMapping("/register")
    public ApiResponse<AuthTokenVO> register(@Valid @RequestBody RegisterRequest registerRequest,
            HttpServletRequest request) {
        // 提取客户端信息并执行用户注册
        return ApiResponse.success(
                authService.registerUser(registerRequest, AuthRequestUtils.extractClient(request)));
    }

    /**
     * 普通用户登录并签发认证令牌
     *
     * @param loginRequest 登录请求参数
     * @param request      HTTP 请求对象
     * @return 包含访问令牌与刷新令牌的统一响应
     */
    @Operation(summary = "普通用户登录")
    @PostMapping("/login")
    public ApiResponse<AuthTokenVO> login(@Valid @RequestBody LoginRequest loginRequest, HttpServletRequest request) {
        // 限定普通用户账户类型并执行登录认证
        return ApiResponse.success(
                authService.login(loginRequest, AccountType.USER, AuthRequestUtils.extractClient(request)));
    }

    /**
     * 使用刷新令牌轮换签发新的认证令牌对
     *
     * @param refreshRequest 刷新令牌请求参数
     * @param request        HTTP 请求对象
     * @return 包含新访问令牌与新刷新令牌的统一响应
     */
    @Operation(summary = "刷新访问令牌")
    @PostMapping("/refresh")
    public ApiResponse<AuthTokenVO> refresh(@Valid @RequestBody RefreshTokenRequest refreshRequest,
            HttpServletRequest request) {
        // 校验刷新令牌并执行会话轮换
        return ApiResponse.success(
                authService.refresh(refreshRequest, AccountType.USER, AuthRequestUtils.extractClient(request)));
    }

    /**
     * 退出当前登录会话并吊销对应刷新令牌
     *
     * @param refreshRequest 刷新令牌请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "退出当前登录会话")
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@Valid @RequestBody RefreshTokenRequest refreshRequest) {
        // 按刷新令牌注销对应普通用户会话
        authSessionService.logoutByRefreshToken(refreshRequest.refreshToken(), AccountType.USER);
        return ApiResponse.success();
    }

    /**
     * 查询当前登录用户的活跃会话列表
     *
     * @param request HTTP 请求对象
     * @return 当前用户的活跃会话视图列表响应
     */
    @Operation(summary = "查询当前用户的活跃登录会话")
    @GetMapping("/sessions")
    public ApiResponse<List<AuthSessionVO>> listSessions(HttpServletRequest request) {
        // 获取当前认证用户并结合请求中的会话 ID 查询活跃会话
        AuthAccount currentUser = AuthContext.requireUser();
        return ApiResponse.success(
                authSessionService.listActiveSessions(currentUser, AuthRequestUtils.parseCurrentSessionId(request)));
    }

    /**
     * 吊销当前用户本人名下的指定登录会话
     *
     * @param sessionId 待吊销的会话主键
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "吊销本人指定登录会话")
    @DeleteMapping("/sessions/{sessionId}")
    public ApiResponse<Void> revokeSession(@PathVariable @Positive(message = "会话 ID 必须大于 0") Long sessionId) {
        // 校验会话归属当前用户并执行吊销
        authSessionService.revokeOwnedSession(AuthContext.requireUser(), sessionId);
        return ApiResponse.success();
    }
}