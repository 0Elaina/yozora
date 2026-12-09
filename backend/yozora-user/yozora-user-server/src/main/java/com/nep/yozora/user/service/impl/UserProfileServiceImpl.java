package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.file.api.client.FileInternalClient;
import com.nep.yozora.file.api.constants.FileApiCode;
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

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final FileInternalClient fileInternalClient;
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

        // 获取并校验新头像文件的合法性，同时获取当前 UTC 时间
        FileObjectDTO file = fetchAndValidateAvatarFile(userId, newAvatarFileId);
        OffsetDateTime now = TimeUtils.utcNow();

        // 更新账号表中的头像文件 ID、对象相对路径与更新时间
        userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                .eq(UserAccount::getId, userId)
                .set(UserAccount::getAvatarFileId, file.id())
                .set(UserAccount::getAvatarObjectKey, file.objectKey())
                .set(UserAccount::getUpdatedAt, now));

        // 存在旧头像文件时静默清理
        if (oldAvatarFileId != null) {
            deleteOldAvatarQuietly(oldAvatarFileId, userId);
        }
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
        if (oldAvatarFileId != null) {
            deleteOldAvatarQuietly(oldAvatarFileId, userId);
        }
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

    /**
     * 获取并校验用户头像文件是否合法
     *
     * @param userId 用户 ID
     * @param fileId 文件 ID
     * @return 校验通过的文件对象
     */
    private FileObjectDTO fetchAndValidateAvatarFile(Long userId, Long fileId) {
        ApiResponse<FileObjectDTO> response;
        try {
            // 调用内部文件服务查询文件元信息
            response = fileInternalClient.getFile(fileId);
        } catch (BusinessException ex) {
            // 文件不存在时转换为头像文件无效异常
            if (FileApiCode.FILE_NOT_FOUND.code().equals(ex.getApiCode().code())) {
                throw new BusinessException(UserApiCode.AVATAR_FILE_INVALID);
            }
            throw ex;
        } catch (FeignException ex) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件服务暂不可用, 请稍后重试", ex);
        }

        // 校验文件存在、为可用的公开图片资源且归属于当前用户
        FileObjectDTO file = response != null ? response.data() : null;
        if (file == null ||
                !file.isAvailablePublicAsset(FileCategory.IMAGE) ||
                !file.isOwnedBy(userId, AccountType.USER)) {
            throw new BusinessException(UserApiCode.AVATAR_FILE_INVALID);
        }
        return file;
    }

    /**
     * 静默删除用户旧头像文件，失败仅记录告警日志
     *
     * @param fileId 旧头像文件 ID
     * @param userId 用户 ID
     */
    private void deleteOldAvatarQuietly(Long fileId, Long userId) {
        try {
            // 调用内部文件服务删除旧头像
            fileInternalClient.deleteFile(fileId);
        } catch (Exception ex) {
            log.warn("清理用户旧头像文件失败: userId={}, fileId={}", userId, fileId, ex);
        }
    }

}