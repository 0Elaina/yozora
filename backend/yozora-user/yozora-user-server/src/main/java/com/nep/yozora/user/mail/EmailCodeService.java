package com.nep.yozora.user.mail;

import com.nep.yozora.user.model.enums.EmailCodePurpose;

/**
 * 邮箱一次性验证码签发、频控与原子核销服务
 */
public interface EmailCodeService {

    /**
     * 仅对指定邮箱与用途施加发送冷却占位（用于公开防枚举静默分支保持一致的 60 秒冷却响应）
     *
     * @param rawEmail 目标邮箱
     * @param purpose  业务用途
     */
    void enforceCooldown(String rawEmail, EmailCodePurpose purpose);

    /**
     * 向指定邮箱发送一次性 6 位验证码（含冷却、每日上限与发送失败回滚）
     *
     * @param rawEmail       目标邮箱
     * @param purpose        业务用途
     * @param boundAccountId 绑定的目标账号 ID（REGISTER 传 null，LOGIN/RESET_PASSWORD/BIND_EMAIL 传归属账号 ID）
     */
    void sendCode(String rawEmail, EmailCodePurpose purpose, Long boundAccountId);

    /**
     * 校验并原子核销邮箱一次性验证码（单次有效，超错次数自动失效）
     *
     * @param rawEmail       目标邮箱
     * @param purpose        业务用途
     * @param inputCode      用户输入的验证码
     * @param boundAccountId 预期归属账号 ID（须与签发时一致，REGISTER 传 null）
     */
    void verifyAndConsume(String rawEmail, EmailCodePurpose purpose, String inputCode, Long boundAccountId);

    /**
     * 原子校验并同时核销同一账号下的一对邮箱一次性验证码（两码全部匹配才一起删除，失败时仅扣减错误一方的剩余次数）
     *
     * @param firstEmail           首个验证码目标邮箱
     * @param firstPurpose         首个验证码用途
     * @param firstCode            首个验证码输入值
     * @param firstInvalidMessage  首个验证码无效时的错误提示
     * @param secondEmail          第二个验证码目标邮箱
     * @param secondPurpose        第二个验证码用途
     * @param secondCode           第二个验证码输入值
     * @param secondInvalidMessage 第二个验证码无效时的错误提示
     * @param boundAccountId       预期归属账号 ID
     */
    void verifyAndConsumePair(
            String firstEmail,
            EmailCodePurpose firstPurpose,
            String firstCode,
            String firstInvalidMessage,
            String secondEmail,
            EmailCodePurpose secondPurpose,
            String secondCode,
            String secondInvalidMessage,
            Long boundAccountId);
}
