package com.nep.yozora.user.utils;

import java.security.SecureRandom;
import java.util.Locale;

import org.springframework.util.StringUtils;

/**
 * 邮箱规范化、脱敏、登录标识判别与默认账号标识生成工具
 */
public final class EmailUtils {
    public static final int VERIFICATION_CODE_LENGTH = 6;

    private static final String USERNAME_PREFIX = "u_";
    private static final String USERNAME_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int USERNAME_RANDOM_LENGTH = 10;
    private static final int NICKNAME_MAX_LENGTH = 48;
    private static final String DEFAULT_NICKNAME = "夜空用户";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private EmailUtils() {
    }

    /**
     * 规范化邮箱地址（去除首尾空白并统一转为小写）
     */
    public static String normalize(String email) {
        if (!StringUtils.hasText(email)) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * 对邮箱进行日志脱敏（例如 alice@qq.com -> a***@qq.com）
     */
    public static String mask(String email) {
        if (!StringUtils.hasText(email)) {
            return "***";
        }
        String trimmed = email.strip();
        int atIndex = trimmed.indexOf('@');
        if (atIndex <= 0 || atIndex == trimmed.length() - 1) {
            return "***";
        }
        String local = trimmed.substring(0, atIndex);
        String domain = trimmed.substring(atIndex);
        int visiblePrefix = local.length() <= 2 ? 1 : 2;
        return local.substring(0, visiblePrefix) + "***" + domain;
    }

    /**
     * 判断登录标识是否为邮箱格式（按是否包含 @ 区分，普通用户名不允许 @）
     */
    public static boolean looksLikeEmail(String identifier) {
        return StringUtils.hasText(identifier) && identifier.indexOf('@') >= 0;
    }

    /**
     * 规范化登录标识（邮箱转小写，用户名保留原大小写并去首尾空白）
     */
    public static String normalizeLoginIdentifier(String identifier) {
        if (!StringUtils.hasText(identifier)) {
            throw new IllegalArgumentException("登录账号不能为空");
        }
        String trimmed = identifier.strip();
        return looksLikeEmail(trimmed) ? trimmed.toLowerCase(Locale.ROOT) : trimmed;
    }

    /**
     * 生成服务端自动分配的唯一内部用户名（形如 u_a8k3m9x2p1）
     */
    public static String generateUsername() {
        StringBuilder sb = new StringBuilder(USERNAME_PREFIX.length() + USERNAME_RANDOM_LENGTH);
        sb.append(USERNAME_PREFIX);
        for (int i = 0; i < USERNAME_RANDOM_LENGTH; i++) {
            sb.append(USERNAME_ALPHABET.charAt(SECURE_RANDOM.nextInt(USERNAME_ALPHABET.length())));
        }
        return sb.toString();
    }

    /**
     * 从规范化邮箱推导默认展示昵称，截断至上限并在异常时回退默认昵称
     */
    public static String deriveNicknameFromEmail(String normalizedEmail) {
        if (!StringUtils.hasText(normalizedEmail)) {
            return DEFAULT_NICKNAME;
        }
        int atIndex = normalizedEmail.indexOf('@');
        String localPart = atIndex > 0 ? normalizedEmail.substring(0, atIndex).strip() : "";
        if (!StringUtils.hasText(localPart)) {
            return DEFAULT_NICKNAME;
        }
        return localPart.length() > NICKNAME_MAX_LENGTH
                ? localPart.substring(0, NICKNAME_MAX_LENGTH)
                : localPart;
    }

    /**
     * 生成固定 6 位纯数字随机验证码
     */
    public static String generateVerificationCode() {
        StringBuilder sb = new StringBuilder(VERIFICATION_CODE_LENGTH);
        for (int i = 0; i < VERIFICATION_CODE_LENGTH; i++) {
            sb.append(SECURE_RANDOM.nextInt(10));
        }
        return sb.toString();
    }
}
