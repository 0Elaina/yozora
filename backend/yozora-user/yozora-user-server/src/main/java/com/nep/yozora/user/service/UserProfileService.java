package com.nep.yozora.user.service;

import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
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
