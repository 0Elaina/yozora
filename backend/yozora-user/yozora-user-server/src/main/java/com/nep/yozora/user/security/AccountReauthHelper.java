package com.nep.yozora.user.security;

import java.util.Objects;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.mail.EmailCodeService;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.enums.EmailCodePurpose;

import lombok.RequiredArgsConstructor;

/**
 * 敏感操作统一当前身份核验器（有密码校验当前密码并接入失败锁定，无密码核销当前绑定邮箱 6 位安全验证码）
 */
@Component
@RequiredArgsConstructor
public class AccountReauthHelper {
    private final LoginGuardService loginGuardService;
    private final PasswordEncoder passwordEncoder;
    private final EmailCodeService emailCodeService;

    /**
     * 校验当前账号敏感操作身份
     */
    public void verifyCurrentIdentity(UserAccount account, String currentPassword, String verificationCode) {
        if (account.hasPassword()) {
            loginGuardService.assertPasswordVerifyNotLocked(account.getAccountType(), account.getId());
            if (!StringUtils.hasText(currentPassword)
                    || !passwordEncoder.matches(currentPassword, account.getPasswordHash())) {
                loginGuardService.recordPasswordVerifyFailure(account.getAccountType(), account.getId());
                throw new BusinessException(UserApiCode.INVALID_CURRENT_PASSWORD);
            }
            loginGuardService.clearPasswordVerifyFailures(account.getAccountType(), account.getId());
            return;
        }

        if (!StringUtils.hasText(account.getEmail())) {
            throw new BusinessException(UserApiCode.EMAIL_CODE_INVALID, "当前账号未绑定邮箱，无法完成安全身份验证");
        }
        emailCodeService.verifyAndConsume(
                account.getEmail(), EmailCodePurpose.VERIFY_IDENTITY, verificationCode, account.getId());
    }

    /**
     * 在行锁（FOR UPDATE）内复核鉴权凭据快照未并发变更，避免改密或换邮箱后复用旧核验结果
     */
    public void assertSnapshotUnchanged(UserAccount before, UserAccount locked) {
        if (!Objects.equals(before.getPasswordHash(), locked.getPasswordHash())
                || (!before.hasPassword() && !Objects.equals(before.getEmail(), locked.getEmail()))) {
            throw new BusinessException(
                    before.hasPassword() ? UserApiCode.INVALID_CURRENT_PASSWORD : UserApiCode.EMAIL_CODE_INVALID);
        }
    }
}
