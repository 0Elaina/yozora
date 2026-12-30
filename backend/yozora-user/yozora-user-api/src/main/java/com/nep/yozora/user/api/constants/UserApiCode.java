package com.nep.yozora.user.api.constants;

import org.springframework.http.HttpStatus;

import com.nep.yozora.common.core.response.ApiCode;

/**
 * 用户与认证服务领域错误码常量
 */
public final class UserApiCode {

    private UserApiCode() {
    }

    public static final ApiCode USERNAME_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "USERNAME_ALREADY_EXISTS", "用户名已被占用");

    public static final ApiCode EMAIL_ALREADY_EXISTS = new ApiCode(
            HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "邮箱已被占用");

    public static final ApiCode EMAIL_NOT_REGISTERED = new ApiCode(
            HttpStatus.NOT_FOUND, "EMAIL_NOT_REGISTERED", "该邮箱尚未注册");

    public static final ApiCode EMAIL_CODE_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "EMAIL_CODE_INVALID", "邮箱验证码错误或已过期");

    public static final ApiCode EMAIL_CODE_TOO_FREQUENT = new ApiCode(
            HttpStatus.TOO_MANY_REQUESTS, "EMAIL_CODE_TOO_FREQUENT", "验证码发送过于频繁，请稍后再试");

    public static final ApiCode EMAIL_CODE_DAILY_LIMIT = new ApiCode(
            HttpStatus.TOO_MANY_REQUESTS, "EMAIL_CODE_DAILY_LIMIT", "今日验证码发送次数已达上限，请明天再试");

    public static final ApiCode EMAIL_SEND_FAILED = new ApiCode(
            HttpStatus.SERVICE_UNAVAILABLE, "EMAIL_SEND_FAILED", "验证码邮件发送失败，请稍后重试");

    public static final ApiCode EMAIL_UNCHANGED = new ApiCode(
            HttpStatus.BAD_REQUEST, "EMAIL_UNCHANGED", "新邮箱不能与当前邮箱相同");

    public static final ApiCode INVALID_CREDENTIALS = new ApiCode(
            HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "账号或密码错误");

    public static final ApiCode ACCOUNT_BANNED = new ApiCode(
            HttpStatus.FORBIDDEN, "ACCOUNT_BANNED", "账号已被封禁");

    public static final ApiCode ACCOUNT_DISABLED = new ApiCode(
            HttpStatus.FORBIDDEN, "ACCOUNT_DISABLED", "账号已被停用");

    public static final ApiCode LOGIN_ATTEMPTS_EXCEEDED = new ApiCode(
            HttpStatus.TOO_MANY_REQUESTS, "LOGIN_ATTEMPTS_EXCEEDED", "登录失败次数过多，请稍后再试");

    public static final ApiCode REFRESH_TOKEN_INVALID = new ApiCode(
            HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "刷新令牌无效或已过期，请重新登录");

    public static final ApiCode SESSION_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "会话不存在");

    public static final ApiCode USER_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "用户不存在");

    public static final ApiCode AVATAR_FILE_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "AVATAR_FILE_INVALID", "头像文件不可用或无权使用");

    public static final ApiCode INVALID_CURRENT_PASSWORD = new ApiCode(
            HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "当前密码不正确");

    public static final ApiCode PASSWORD_UNCHANGED = new ApiCode(
            HttpStatus.BAD_REQUEST, "PASSWORD_UNCHANGED", "新密码不能与当前密码相同");
}
