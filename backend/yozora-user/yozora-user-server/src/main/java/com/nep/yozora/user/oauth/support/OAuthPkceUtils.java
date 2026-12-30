package com.nep.yozora.user.oauth.support;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

import org.springframework.util.StringUtils;

/**
 * OAuth 2.0 随机令牌、PKCE (S256) 与站内回跳路径校验工具
 */
public final class OAuthPkceUtils {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTE_LENGTH = 32;
    private static final String DEFAULT_REDIRECT_PATH = "/";

    private OAuthPkceUtils() {
    }

    /**
     * 生成 URL 安全的 256-bit 随机令牌（用于 state、ticket 与 PKCE code_verifier）
     */
    public static String generateOpaqueToken() {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * 计算 RFC 7636 S256 挑战码
     */
    public static String computeS256Challenge(String codeVerifier) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(codeVerifier.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("缺少 SHA-256 算法支持", ex);
        }
    }

    /**
     * 规范化并校验站内相对回跳路径，阻断开放重定向
     */
    public static String sanitizeRedirectPath(String raw) {
        if (!StringUtils.hasText(raw)) {
            return DEFAULT_REDIRECT_PATH;
        }
        String trimmed = raw.strip();
        if (!trimmed.startsWith("/")
                || trimmed.startsWith("//")
                || trimmed.indexOf('\\') >= 0
                || trimmed.indexOf('\r') >= 0
                || trimmed.indexOf('\n') >= 0) {
            return DEFAULT_REDIRECT_PATH;
        }
        return trimmed;
    }
}
