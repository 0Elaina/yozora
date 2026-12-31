package com.nep.yozora.user.service;

import com.nep.yozora.user.model.dto.SendBindEmailCodeRequest;
import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
import com.nep.yozora.user.model.dto.UpdateEmailRequest;
import com.nep.yozora.user.model.dto.UpdateUserProfileRequest;
import com.nep.yozora.user.model.vo.UserProfileVO;

public interface UserProfileService {
    /**
     * 获取当前用户的个人资料
     *
     * @param userId 用户 ID
     * @return 用户资料视图对象
     */
    UserProfileVO getCurrentProfile(Long userId);

    /**
     * 更新用户基础资料信息
     *
     * @param userId  用户 ID
     * @param request 更新资料请求参数
     */
    void updateProfile(Long userId, UpdateUserProfileRequest request);

    /**
     * 向当前用户已绑定邮箱发送敏感操作安全身份验证码（用于无密码账号首设密码、更换邮箱、绑定与解绑第三方账号）
     *
     * @param userId    用户 ID
     * @param sessionId 当前会话 ID
     */
    void sendSecurityVerificationCode(Long userId, Long sessionId);

    /**
     * 向待绑定或更换的新邮箱发送验证码
     *
     * @param userId    用户 ID
     * @param sessionId 当前会话 ID
     * @param request   发送绑定邮箱验证码请求
     */
    void sendBindEmailCode(Long userId, Long sessionId, SendBindEmailCodeRequest request);

    /**
     * 校验活跃会话、当前身份（有密码验密码，无密码验当前邮箱安全验证码）与新邮箱验证码并绑定或更换邮箱
     *
     * @param userId    用户 ID
     * @param sessionId 当前会话 ID
     * @param request   绑定或更换邮箱请求
     */
    void updateEmail(Long userId, Long sessionId, UpdateEmailRequest request);

    /**
     * 更新用户头像并清理旧头像文件
     *
     * @param userId  用户 ID
     * @param request 更新头像请求参数
     */
    void updateAvatar(Long userId, UpdateAvatarRequest request);

    /**
     * 移除用户头像并清理旧头像文件
     *
     * @param userId 用户 ID
     */
    void removeAvatar(Long userId);
}
