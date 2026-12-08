package com.nep.yozora.common.jwt;

import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.common.core.context.AuthHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.jwt.constants.JwtClaims;
import com.nep.yozora.common.jwt.model.JwtAccessPayload;
import com.nep.yozora.common.jwt.model.JwtRefreshPayload;
import com.nep.yozora.common.jwt.properties.YozoraJwtProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * JWT 编解码组件，统一封装 HS256 访问令牌与刷新令牌的签发和无状态验签
 */
public class JwtTokenCodec {

    private final YozoraJwtProperties properties;
    private final MACSigner macSigner;
    private final MACVerifier macVerifier;

    public JwtTokenCodec(YozoraJwtProperties properties) {
        if (!StringUtils.hasText(properties.secret())) {
            throw new IllegalStateException("JWT 密钥不能为空");
        }
        byte[] secretBytes;
        try {
            secretBytes = Base64.getDecoder().decode(properties.secret().strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT 密钥 Base64 解码失败", ex);
        }
        if (secretBytes.length < 32) {
            throw new IllegalStateException("JWT 密钥解码后长度不能少于 32 字节");
        }

        this.properties = properties;
        try {
            this.macSigner = new MACSigner(secretBytes);
            this.macVerifier = new MACVerifier(secretBytes);
        } catch (JOSEException ex) {
            throw new IllegalStateException("初始化 JWT 签名与验签器失败", ex);
        }
    }

    /**
     * 签发访问令牌
     *
     * @param account   已认证账号信息
     * @param sessionId 会话主键 ID
     * @return 签名后的 JWT 字符串
     */
    public String issueAccessToken(AuthAccount account, Long sessionId) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(account.accountId()))
                .issuer(properties.issuer())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(properties.accessTtl())))
                .jwtID(UUID.randomUUID().toString())
                .claim(JwtClaims.TOKEN_TYPE, JwtClaims.TOKEN_TYPE_ACCESS)
                .claim(JwtClaims.ACCOUNT_TYPE, account.accountType().name())
                .claim(JwtClaims.ROLE, account.role())
                .claim(JwtClaims.SESSION_ID, sessionId)
                .build();
        return sign(claims);
    }

    /**
     * 签发刷新令牌
     *
     * @param accountId   账号主键 ID
     * @param accountType 账号类型
     * @param sessionId   会话主键 ID
     * @param refreshJti  刷新令牌唯一标识
     * @param expiresAt   过期时间
     * @return 签名后的 JWT 字符串
     */
    public String issueRefreshToken(Long accountId, AccountType accountType, Long sessionId,
            String refreshJti, OffsetDateTime expiresAt) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(accountId))
                .issuer(properties.issuer())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt.toInstant()))
                .jwtID(refreshJti)
                .claim(JwtClaims.TOKEN_TYPE, JwtClaims.TOKEN_TYPE_REFRESH)
                .claim(JwtClaims.ACCOUNT_TYPE, accountType.name())
                .claim(JwtClaims.SESSION_ID, sessionId)
                .build();
        return sign(claims);
    }

    /**
     * 校验并解析访问令牌（供网关无状态鉴权使用）
     *
     * @param token 待验签的访问令牌
     * @return 验签通过后的访问令牌载荷
     */
    public JwtAccessPayload verifyAccessToken(String token) {
        JWTClaimsSet claims = verifyAndExtractClaims(token, JwtClaims.TOKEN_TYPE_ACCESS, ApiCode.UNAUTHORIZED);
        try {
            Long accountId = parsePositiveAccountId(claims, ApiCode.UNAUTHORIZED);
            AccountType accountType = parseAccountType(claims, ApiCode.UNAUTHORIZED);
            String role = AuthHeaders.normalizeRole(claims.getStringClaim(JwtClaims.ROLE));
            Long sessionId = parsePositiveSessionId(claims, ApiCode.UNAUTHORIZED);
            if (!StringUtils.hasText(role)) {
                throw new BusinessException(ApiCode.UNAUTHORIZED);
            }
            return new JwtAccessPayload(new AuthAccount(accountId, accountType, role), sessionId);
        } catch (ParseException ex) {
            throw new BusinessException(ApiCode.UNAUTHORIZED);
        }
    }

    /**
     * 校验并解析刷新令牌（供用户认证服务刷新与退出使用）
     *
     * @param token               待验签的刷新令牌
     * @param expectedAccountType 期望的账号类型
     * @param invalidCode         验签失败时抛出的业务错误码
     * @return 验签通过后的刷新令牌载荷
     */
    public JwtRefreshPayload verifyRefreshToken(String token, AccountType expectedAccountType, ApiCode invalidCode) {
        JWTClaimsSet claims = verifyAndExtractClaims(token, JwtClaims.TOKEN_TYPE_REFRESH, invalidCode);
        try {
            AccountType accountType = parseAccountType(claims, invalidCode);
            if (accountType != expectedAccountType) {
                throw new BusinessException(invalidCode);
            }
            Long accountId = parsePositiveAccountId(claims, invalidCode);
            Long sessionId = parsePositiveSessionId(claims, invalidCode);
            String jti = claims.getJWTID();
            if (!StringUtils.hasText(jti)) {
                throw new BusinessException(invalidCode);
            }
            return new JwtRefreshPayload(accountId, accountType, sessionId, jti.strip());
        } catch (ParseException ex) {
            throw new BusinessException(invalidCode);
        }
    }

    public long accessExpiresInSeconds() {
        return properties.accessTtl().toSeconds();
    }

    public Duration refreshTtl() {
        return properties.refreshTtl();
    }

    private JWTClaimsSet verifyAndExtractClaims(String token, String expectedTokenType, ApiCode invalidCode) {
        if (!StringUtils.hasText(token)) {
            throw new BusinessException(invalidCode);
        }
        try {
            SignedJWT signedJwt = SignedJWT.parse(token.strip());
            if (!JWSAlgorithm.HS256.equals(signedJwt.getHeader().getAlgorithm())
                    || !signedJwt.verify(macVerifier)) {
                throw new BusinessException(invalidCode);
            }
            JWTClaimsSet claims = signedJwt.getJWTClaimsSet();
            if (!properties.issuer().equals(claims.getIssuer())) {
                throw new BusinessException(invalidCode);
            }
            Date expirationTime = claims.getExpirationTime();
            if (expirationTime == null
                    || expirationTime.toInstant().plus(properties.clockSkew()).isBefore(Instant.now())) {
                throw new BusinessException(invalidCode);
            }
            if (!expectedTokenType.equals(claims.getStringClaim(JwtClaims.TOKEN_TYPE))) {
                throw new BusinessException(invalidCode);
            }
            return claims;
        } catch (ParseException | JOSEException ex) {
            throw new BusinessException(invalidCode);
        }
    }

    private Long parsePositiveAccountId(JWTClaimsSet claims, ApiCode invalidCode) {
        String subject = claims.getSubject();
        if (!StringUtils.hasText(subject)) {
            throw new BusinessException(invalidCode);
        }
        try {
            long accountId = Long.parseLong(subject.strip());
            if (accountId <= 0) {
                throw new BusinessException(invalidCode);
            }
            return accountId;
        } catch (NumberFormatException ex) {
            throw new BusinessException(invalidCode);
        }
    }

    private AccountType parseAccountType(JWTClaimsSet claims, ApiCode invalidCode) throws ParseException {
        AccountType accountType = AccountType.fromHeader(claims.getStringClaim(JwtClaims.ACCOUNT_TYPE));
        if (accountType == null) {
            throw new BusinessException(invalidCode);
        }
        return accountType;
    }

    private Long parsePositiveSessionId(JWTClaimsSet claims, ApiCode invalidCode) throws ParseException {
        Long sessionId = claims.getLongClaim(JwtClaims.SESSION_ID);
        if (sessionId == null || sessionId <= 0) {
            throw new BusinessException(invalidCode);
        }
        return sessionId;
    }

    private String sign(JWTClaimsSet claimsSet) {
        SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claimsSet);
        try {
            signedJwt.sign(macSigner);
        } catch (JOSEException ex) {
            throw new IllegalStateException("JWT 签发失败", ex);
        }
        return signedJwt.serialize();
    }
}
