package com.nep.yozora.user.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.nep.yozora.user.model.dto.SendBindEmailCodeRequest;
import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
import com.nep.yozora.user.model.dto.UpdateEmailRequest;
import com.nep.yozora.user.model.dto.UpdateUserProfileRequest;
import com.nep.yozora.user.model.vo.UserProfileVO;
import com.nep.yozora.user.security.AuthCookieHelper;
import com.nep.yozora.user.service.AuthService;
import com.nep.yozora.user.service.UserProfileService;
import com.nep.yozora.user.utils.AuthRequestUtils;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "个人资料接口")
@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserProfileController {
    private final UserProfileService userProfileService;
    private final AuthService authService;
    private final AuthCookieHelper authCookieHelper;

    /**
     * 查询当前登录用户的个人完整资料
     *
     * @return 当前用户个人资料视图响应
     */
    @Operation(summary = "查询当前用户个人资料")
    @GetMapping
    public ApiResponse<UserProfileVO> getCurrentProfile() {
        return ApiResponse.success(
                userProfileService.getCurrentProfile(AuthContext.requireUser().accountId()));
    }

    /**
     * 更新当前登录用户的个人基础资料
     *
     * @param request 编辑资料请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新当前用户个人资料")
    @PutMapping
    public ApiResponse<Void> updateProfile(@Valid @RequestBody UpdateUserProfileRequest request) {
        userProfileService.updateProfile(AuthContext.requireUser().accountId(), request);
        return ApiResponse.success();
    }

    /**
     * 更新当前登录用户的个人头像
     *
     * @param request 更新头像请求参数
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "更新当前用户头像")
    @PutMapping("/avatar")
    public ApiResponse<Void> updateAvatar(@Valid @RequestBody UpdateAvatarRequest request) {
        userProfileService.updateAvatar(AuthContext.requireUser().accountId(), request);
        return ApiResponse.success();
    }

    /**
     * 移除当前登录用户的个人头像
     *
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "移除当前用户头像")
    @DeleteMapping("/avatar")
    public ApiResponse<Void> removeAvatar() {
        userProfileService.removeAvatar(AuthContext.requireUser().accountId());
        return ApiResponse.success();
    }

    @Operation(summary = "向当前绑定邮箱发送安全身份验证码")
    @PostMapping("/security/code")
    public ApiResponse<Void> sendSecurityVerificationCode(HttpServletRequest httpRequest) {
        userProfileService.sendSecurityVerificationCode(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest));
        return ApiResponse.success();
    }

    @Operation(summary = "发送绑定或更换邮箱验证码")
    @PostMapping("/email/code")
    public ApiResponse<Void> sendBindEmailCode(@Valid @RequestBody SendBindEmailCodeRequest request,
            HttpServletRequest httpRequest) {
        userProfileService.sendBindEmailCode(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                request);
        return ApiResponse.success();
    }

    @Operation(summary = "绑定或更换当前用户邮箱")
    @PutMapping("/email")
    public ApiResponse<Void> updateEmail(@Valid @RequestBody UpdateEmailRequest request,
            HttpServletRequest httpRequest) {
        userProfileService.updateEmail(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                request);
        return ApiResponse.success();
    }

    /**
     * 修改当前登录用户的登录密码并吊销所有活跃会话
     *
     * @param request     修改密码请求参数
     * @param httpRequest HTTP 请求对象
     * @param response    HTTP 响应对象
     * @return 空数据的统一成功响应
     */
    @Operation(summary = "修改当前用户密码")
    @PutMapping("/password")
    public ApiResponse<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
            HttpServletRequest httpRequest, HttpServletResponse response) {
        authService.changePassword(
                AuthContext.requireUser().accountId(),
                AuthRequestUtils.parseCurrentSessionId(httpRequest),
                AccountType.USER,
                request);
        authCookieHelper.clearRefreshToken(response, AccountType.USER);
        return ApiResponse.success();
    }
}
