package com.nep.yozora.user.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.mail.EmailCodeService;
import com.nep.yozora.user.mapper.UserAccountMapper;
import com.nep.yozora.user.mapper.UserProfileMapper;
import com.nep.yozora.user.model.dto.SendBindEmailCodeRequest;
import com.nep.yozora.user.model.dto.UpdateAvatarRequest;
import com.nep.yozora.user.model.dto.UpdateEmailRequest;
import com.nep.yozora.user.model.dto.UpdateUserProfileRequest;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.model.enums.EmailCodePurpose;
import com.nep.yozora.user.model.vo.UserProfileVO;
import com.nep.yozora.user.security.LoginGuardService;
import com.nep.yozora.user.service.AuthSessionService;
import com.nep.yozora.user.service.UserProfileService;
import com.nep.yozora.user.utils.EmailUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {
    private final UserAccountMapper userAccountMapper;
    private final UserProfileMapper userProfileMapper;
    private final FileAssetHelper fileAssetHelper;
    private final FileCleanupOutboxHelper fileCleanupOutboxHelper;
    private final FileUrlResolver fileUrlResolver;
    private final EmailCodeService emailCodeService;
    private final AuthSessionService authSessionService;
    private final LoginGuardService loginGuardService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;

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

    @Override
    public void sendBindEmailCode(Long userId, Long sessionId, SendBindEmailCodeRequest request) {
        authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
        UserAccount account = requireActiveUserAccount(userId);
        String newEmail = EmailUtils.normalize(request.email());
        if (newEmail.equals(account.getEmail())) {
            throw new BusinessException(UserApiCode.EMAIL_UNCHANGED);
        }
        assertEmailNotOccupiedByOther(userId, newEmail);
        emailCodeService.sendCode(newEmail, EmailCodePurpose.BIND_EMAIL, userId);
    }

    @Override
    public void updateEmail(Long userId, Long sessionId, UpdateEmailRequest request) {
        authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
        UserAccount account = requireActiveUserAccount(userId);
        String originalEmail = account.getEmail();
        String originalPasswordHash = account.getPasswordHash();
        String newEmail = EmailUtils.normalize(request.email());
        if (newEmail.equals(originalEmail)) {
            throw new BusinessException(UserApiCode.EMAIL_UNCHANGED);
        }
        assertEmailNotOccupiedByOther(userId, newEmail);

        // 有密码账号换绑或首绑邮箱前须校验当前密码（接入账号维度失败计数防爆破），避免先核销验证码再因密码输错作废
        if (account.hasPassword()) {
            loginGuardService.assertPasswordVerifyNotLocked(AccountType.USER, userId);
            if (!StringUtils.hasText(request.currentPassword())
                    || !passwordEncoder.matches(request.currentPassword(), originalPasswordHash)) {
                loginGuardService.recordPasswordVerifyFailure(AccountType.USER, userId);
                throw new BusinessException(UserApiCode.INVALID_CURRENT_PASSWORD);
            }
            loginGuardService.clearPasswordVerifyFailures(AccountType.USER, userId);
        }

        emailCodeService.verifyAndConsume(newEmail, EmailCodePurpose.BIND_EMAIL, request.code(), userId);

        transactionTemplate.executeWithoutResult(status -> {
            UserAccount locked = assertActiveUserAccount(userAccountMapper.selectByIdForUpdate(userId));
            authSessionService.requireActiveAccessSession(sessionId, userId, AccountType.USER);
            if (!Objects.equals(originalPasswordHash, locked.getPasswordHash())) {
                throw new BusinessException(UserApiCode.INVALID_CURRENT_PASSWORD);
            }
            if (newEmail.equals(locked.getEmail()) || !Objects.equals(originalEmail, locked.getEmail())) {
                throw new BusinessException(UserApiCode.EMAIL_UNCHANGED);
            }
            try {
                LambdaUpdateWrapper<UserAccount> updateWrapper = new LambdaUpdateWrapper<UserAccount>()
                        .eq(UserAccount::getId, userId)
                        .set(UserAccount::getEmail, newEmail)
                        .set(UserAccount::getUpdatedAt, TimeUtils.utcNow());
                if (originalEmail == null) {
                    updateWrapper.isNull(UserAccount::getEmail);
                } else {
                    updateWrapper.eq(UserAccount::getEmail, originalEmail);
                }
                int updated = userAccountMapper.update(null, updateWrapper);
                if (updated == 0) {
                    throw new BusinessException(UserApiCode.EMAIL_UNCHANGED);
                }
            } catch (DuplicateKeyException ex) {
                throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS);
            }
        });
    }

    private void assertEmailNotOccupiedByOther(Long userId, String normalizedEmail) {
        Long count = userAccountMapper.selectCount(new LambdaQueryWrapper<UserAccount>()
                .eq(UserAccount::getAccountType, AccountType.USER)
                .eq(UserAccount::getEmail, normalizedEmail)
                .ne(UserAccount::getId, userId));
        if (count != null && count > 0) {
            throw new BusinessException(UserApiCode.EMAIL_ALREADY_EXISTS);
        }
    }

    /**
     * 更新用户头像并在同一事务内写入旧头像清理 Outbox 事件
     *
     * @param userId  用户 ID
     * @param request 更新头像请求参数
     */
    @Override
    public void updateAvatar(Long userId, UpdateAvatarRequest request) {
        // 前置校验正常状态账号，若新旧头像文件 ID 一致直接幂等返回
        UserAccount account = requireActiveUserAccount(userId);
        Long newAvatarFileId = request.avatarFileId();
        if (newAvatarFileId.equals(account.getAvatarFileId())) {
            return;
        }

        // 事务外原子校验并独占认领当前用户上传的公开图片头像资源
        FileObjectDTO file = fileAssetHelper.claimPublicAsset(
                newAvatarFileId, FileCategory.IMAGE, userId, AccountType.USER, UserApiCode.AVATAR_FILE_INVALID);

        // 本地短事务内行锁账号记录、更新头像并同事务写入旧头像清理 Outbox；仅在明确回滚时补偿新头像
        fileCleanupOutboxHelper.executeWithoutResultWithRollbackCompensation(
                transactionTemplate,
                List.of(file.id()),
                "userId=" + userId,
                () -> {
                    UserAccount locked = assertActiveUserAccount(userAccountMapper.selectByIdForUpdate(userId));
                    Long oldAvatarFileId = locked.getAvatarFileId();
                    OffsetDateTime now = TimeUtils.utcNow();

                    userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                            .eq(UserAccount::getId, userId)
                            .set(UserAccount::getAvatarFileId, file.id())
                            .set(UserAccount::getAvatarObjectKey, file.objectKey())
                            .set(UserAccount::getUpdatedAt, now));

                    if (oldAvatarFileId != null && !oldAvatarFileId.equals(file.id())) {
                        fileCleanupOutboxHelper.publishFileIdInTransaction(oldAvatarFileId);
                    }
                });
    }

    /**
     * 移除用户头像并在同一事务内写入旧头像清理 Outbox 事件
     *
     * @param userId 用户 ID
     */
    @Override
    public void removeAvatar(Long userId) {
        transactionTemplate.executeWithoutResult(status -> {
            UserAccount locked = assertActiveUserAccount(userAccountMapper.selectByIdForUpdate(userId));
            Long oldAvatarFileId = locked.getAvatarFileId();
            if (oldAvatarFileId == null && locked.getAvatarObjectKey() == null) {
                return;
            }

            userAccountMapper.update(null, new LambdaUpdateWrapper<UserAccount>()
                    .eq(UserAccount::getId, userId)
                    .set(UserAccount::getAvatarFileId, null)
                    .set(UserAccount::getAvatarObjectKey, null)
                    .set(UserAccount::getUpdatedAt, TimeUtils.utcNow()));

            if (oldAvatarFileId != null) {
                fileCleanupOutboxHelper.publishFileIdInTransaction(oldAvatarFileId);
            }
        });
    }

    /**
     * 查询并校验处于正常状态的普通用户账号
     *
     * @param userId 用户 ID
     * @return 正常状态的用户账号
     */
    private UserAccount requireActiveUserAccount(Long userId) {
        return assertActiveUserAccount(userAccountMapper.selectById(userId));
    }

    private UserAccount assertActiveUserAccount(UserAccount account) {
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