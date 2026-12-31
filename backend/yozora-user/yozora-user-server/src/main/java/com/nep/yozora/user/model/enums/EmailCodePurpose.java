package com.nep.yozora.user.model.enums;

/**
 * 邮箱验证码业务用途枚举
 */
public enum EmailCodePurpose {
    REGISTER("注册账号", true),
    LOGIN("登录验证", true),
    RESET_PASSWORD("重置密码", true),
    BIND_EMAIL("绑定或更换邮箱", false),
    VERIFY_IDENTITY("安全身份验证", false);

    private final String displayName;
    private final boolean publicPurpose;

    EmailCodePurpose(String displayName, boolean publicPurpose) {
        this.displayName = displayName;
        this.publicPurpose = publicPurpose;
    }

    public String displayName() {
        return displayName;
    }

    /**
     * 是否允许通过公开未登录发码端点发送
     */
    public boolean isPublicPurpose() {
        return publicPurpose;
    }
}
