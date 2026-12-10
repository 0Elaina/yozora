package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
import com.nep.yozora.user.model.dto.UpdateUserProfileRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.vo.UserProfileVO;
import com.nep.yozora.user.service.UserProfileService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final FileAssetHelper fileAssetHelper;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 获取当前用户的个人资料
     *
     * @param userId 用户 ID
     * @return 用户资料视图对象
     */
    @Override
    public UserProfileVO getCurrentProfile(Long userId) {
        // 校验并获取活跃的用户账号与资料
        UserAccount account = requireActiveUserAccount(userId);
        UserProfile profile = requireUserProfile(userId);
        return UserProfileVO.of(account, profile, fileUrlResolver.resolvePublicUrl(account.getAvatarObjectKey()));
    }

    /**
     * 更新用户基础资料信息
     *
     * @param userId  用户 ID
     * @param request 更新资料请求参数
     */
    @Override
    @Transactional
    public void updateProfile(Long userId, UpdateUserProfileRequest request) {
        // 校验用户账号是否处于正常可用状态
        requireActiveUserAccount(userId);

        // 清洗昵称与简介文本并获取当前 UTC 时间
        String nickname = request.nickname().strip();
        String bio = StringUtils.hasText(request.bio()) ? request.bio().strip() : null;
        OffsetDateTime now = TimeUtils.utcNow();

        // 更新账号表中的昵称与更新时间
        userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, userId)
                .set(UserAccount::getNickname, nickname)
                .set(UserAccount::getUpdatedAt, now));

        // 更新用户资料表中的简介、性别与生日信息
        int updated = userProfileMapper.update(null, new LambdaUpdateWrapper<UserProfile>()
                .eq(UserProfile::getUserId, userId)
                .set(UserProfile::getBio, bio)
                .set(UserProfile::getGender, request.gender())
                .set(UserProfile::getBirthday, request.birthday())
                .set(UserProfile::getUpdatedAt, now));

        // 资料记录不存在时抛出用户不存在异常
        if (updated == 0) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }
    }

    /**
     * 更新用户头像并清理旧头像文件
     *
     * @param userId  用户 ID
     * @param request 更新头像请求参数
     */
    @Override
    public void updateAvatar(Long userId, UpdateAvatarRequest request) {
        // 校验并获取正常状态的用户账号及新旧头像文件 ID
        UserAccount account = requireActiveUserAccount(userId);
        Long newAvatarFileId = request.avatarFileId();
        Long oldAvatarFileId = account.getAvatarFileId();

        // 新旧头像文件 ID 一致时无需更新
        if (newAvatarFileId.equals(oldAvatarFileId)) {
            return;
        }

        // 获取并校验新头像文件为当前用户上传的公开图片资源
        FileObjectDTO file = fileAssetHelper.requirePublicAsset(
                newAvatarFileId, FileCategory.IMAGE, UserApiCode.AVATAR_FILE_INVALID);
        if (!file.isOwnedBy(userId, AccountType.USER)) {
            throw new BusinessException(UserApiCode.AVATAR_FILE_INVALID);
        }
        OffsetDateTime now = TimeUtils.utcNow();

        // 更新账号表中的头像文件 ID、对象相对路径与更新时间
        userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, userId)
                .set(UserAccount::getAvatarFileId, file.id())
                .set(UserAccount::getAvatarObjectKey, file.objectKey())
                .set(UserAccount::getUpdatedAt, now));

        // 存在旧头像文件时静默清理
        fileAssetHelper.deleteQuietly(oldAvatarFileId);
    }

    /**
     * 移除用户头像并清理旧头像文件
     *
     * @param userId 用户 ID
     */
    @Override
    public void removeAvatar(Long userId) {
        // 校验并获取正常状态的用户账号及旧头像文件 ID
        UserAccount account = requireActiveUserAccount(userId);
        Long oldAvatarFileId = account.getAvatarFileId();

        // 当前无头像信息时直接返回
        if (oldAvatarFileId == null && account.getAvatarObjectKey() == null) {
            return;
        }

        // 清空账号表中的头像文件 ID、对象相对路径并更新时间戳
        userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, userId)
                .set(UserAccount::getAvatarFileId, null)
                .set(UserAccount::getAvatarObjectKey, null)
                .set(UserAccount::getUpdatedAt, TimeUtils.utcNow()));

        // 存在旧头像文件时静默清理
        fileAssetHelper.deleteQuietly(oldAvatarFileId);
    }

    /**
     * 查询并校验处于正常状态的普通用户账号
     *
     * @param userId 用户 ID
     * @return 正常状态的用户账号
     */
    private UserAccount requireActiveUserAccount(Long userId) {
        // 查询账号并校验是否为普通用户类型
        UserAccount account = userAccountMapper.selectById(userId);
        if (account == null || account.getAccountType() != AccountType.USER) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }

        // 按账号状态校验是否可用
        switch (account.getStatus()) {
            case ACTIVE -> {
            }
            case BANNED -> throw new BusinessException(UserApiCode.ACCOUNT_BANNED);
            case DISABLED -> throw new BusinessException(UserApiCode.ACCOUNT_DISABLED);
        }

        return account;
    }

    /**
     * 查询用户资料，不存在时抛出异常
     *
     * @param userId 用户 ID
     * @return 用户资料实体
     */
    private UserProfile requireUserProfile(Long userId) {
        // 根据用户 ID 查询资料记录
        UserProfile profile = userProfileMapper.selectById(userId);
        if (profile == null) {
            throw new BusinessException(UserApiCode.USER_NOT_FOUND);
        }
        return profile;
    }

}