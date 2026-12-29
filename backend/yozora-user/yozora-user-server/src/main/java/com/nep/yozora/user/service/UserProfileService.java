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
     * 向待绑定或更换的新邮箱发送验证码
     *
     * @param userId  用户 ID
     * @param request 发送绑定邮箱验证码请求
     */
    void sendBindEmailCode(Long userId, SendBindEmailCodeRequest request);

    /**
     * 校验验证码并绑定或更换当前用户邮箱
     *
     * @param userId  用户 ID
     * @param request 绑定或更换邮箱请求
     */
    void updateEmail(Long userId, UpdateEmailRequest request);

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
