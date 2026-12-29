package com.nep.yozora.user.mail;

import com.nep.yozora.user.model.enums.EmailCodePurpose;

/**
 * 邮箱一次性验证码签发、频控与原子核销服务
 */
public interface EmailCodeService {

    /**
     * 向指定邮箱发送一次性验证码（含冷却、每日上限与发送失败回滚）
     *
     * @param rawEmail 目标邮箱
     * @param purpose  业务用途
     */
    void sendCode(String rawEmail, EmailCodePurpose purpose);

    /**
     * 校验并原子核销邮箱一次性验证码（单次有效，超错次数自动失效）
     *
     * @param rawEmail  目标邮箱
     * @param purpose   业务用途
     * @param inputCode 用户输入的验证码
     */
    void verifyAndConsume(String rawEmail, EmailCodePurpose purpose, String inputCode);
}
