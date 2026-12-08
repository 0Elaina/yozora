package com.nep.yozora.user.security;

import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.JwtClaims;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.user.api.constants.UserApiCode;
import com.nep.yozora.user.config.properties.JwtProperties;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
 * JWT 令牌服务，负责访问令牌与刷新令牌的签发和校验
 */
@Service
public class JwtTokenService {

    /**
     * 刷新令牌解析载荷
     *
     * @param accountId   账户主键
     * @param accountType 账户类型
     * @param sessionId   会话主键
     * @param jti         令牌唯一标识
     */
    public record RefreshTokenPayload(
            Long accountId,
            AccountType accountType,
            Long sessionId,
            String jti) {
    }

    private final JwtProperties jwtProperties;
    private final MACSigner macSigner;
    private final MACVerifier macVerifier;

    /**
     * 初始化 JWT 签名与验签组件
     *
     * @param jwtProperties JWT 配置属性
     */
    public JwtTokenService(JwtProperties jwtProperties) {
        byte[] bytes;
        try {
            // 解码 Base64 密钥并校验字节长度满足 HS256 最低安全要求
            bytes = Base64.getDecoder().decode(jwtProperties.secret().strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("JWT 密钥 Base64 解码失败", e);
        }
        if (bytes.length < 32) {
            throw new IllegalStateException("JWT 密钥解码后长度不能少于 32 字节");
        }
        this.jwtProperties = jwtProperties;
        try {
            this.macSigner = new MACSigner(bytes);
            this.macVerifier = new MACVerifier(bytes);
        } catch (JOSEException e) {
            throw new IllegalStateException("初始化 JWT 签名器失败", e);
        }
    }

    /**
     * 签发访问令牌
     *
     * @param account   用户账户信息
     * @param sessionId 会话主键
     * @return 序列化后的 JWT 访问令牌字符串
     */
    public String issueAccessToken(UserAccount account, Long sessionId) {
        Instant now = Instant.now();
        // 组装标准声明与业务扩展声明
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(account.getId()))
                .issuer(jwtProperties.issuer())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(jwtProperties.accessTtl())))
                .jwtID(UUID.randomUUID().toString())
                .claim(JwtClaims.TOKEN_TYPE, JwtClaims.TOKEN_TYPE_ACCESS)
                .claim(JwtClaims.ACCOUNT_TYPE, account.getAccountType().name())
                .claim(JwtClaims.ROLES, List.copyOf(account.roleSet()))
                .claim(JwtClaims.SESSION_ID, sessionId)
                .build();
        return sign(claims);
    }

    /**
     * 签发刷新令牌
     *
     * @param account    用户账户信息
     * @param sessionId  会话主键
     * @param refreshJti 刷新令牌唯一标识
     * @param expiresAt  过期时间
     * @return 序列化后的 JWT 刷新令牌字符串
     */
    public String issueRefreshToken(UserAccount account, Long sessionId, String refreshJti, OffsetDateTime expiresAt) {
        Instant now = Instant.now();
        // 构建刷新令牌声明集，不包含角色列表以精简载荷
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(account.getId()))
                .issuer(jwtProperties.issuer())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt.toInstant()))
                .jwtID(refreshJti)
                .claim(JwtClaims.TOKEN_TYPE, JwtClaims.TOKEN_TYPE_REFRESH)
                .claim(JwtClaims.ACCOUNT_TYPE, account.getAccountType().name())
                .claim(JwtClaims.SESSION_ID, sessionId)
                .build();
        return sign(claims);
    }

    /**
     * 解析并校验刷新令牌
     *
     * @param token               待解析的刷新令牌字符串
     * @param expectedAccountType 期望的账户类型
     * @return 校验通过后的刷新令牌载荷
     */
    public RefreshTokenPayload parseRefreshToken(String token, AccountType expectedAccountType) {
        if (!StringUtils.hasText(token)) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }

        try {
            SignedJWT signedJWT = SignedJWT.parse(token.strip());
            // 校验签名算法与签名合法性
            if (!JWSAlgorithm.HS256.equals(signedJWT.getHeader().getAlgorithm())
                    || !signedJWT.verify(macVerifier)) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
            // 校验签发者是否匹配
            if (!jwtProperties.issuer().equals(claims.getIssuer())) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 结合时钟偏移容忍度校验令牌是否过期
            Date expirationTime = claims.getExpirationTime();
            if (expirationTime == null
                    || expirationTime.toInstant().plus(jwtProperties.clockSkew()).isBefore(Instant.now())) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 校验令牌类型必须为刷新令牌
            if (!JwtClaims.TOKEN_TYPE_REFRESH.equals(claims.getStringClaim(JwtClaims.TOKEN_TYPE))) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 校验账户类型与预期一致
            AccountType accountType = AccountType.fromHeader(claims.getStringClaim(JwtClaims.ACCOUNT_TYPE));
            if (accountType == null || accountType != expectedAccountType) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 解析并校验账户主键合法性
            String subject = claims.getSubject();
            if (!StringUtils.hasText(subject)) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }
            Long accountId = Long.valueOf(subject.strip());
            if (accountId <= 0) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 解析并校验会话主键合法性
            Long sessionId = claims.getLongClaim(JwtClaims.SESSION_ID);
            if (sessionId == null || sessionId <= 0) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            // 提取并校验令牌唯一标识非空
            String jti = claims.getJWTID();
            if (!StringUtils.hasText(jti)) {
                throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
            }

            return new RefreshTokenPayload(accountId, accountType, sessionId, jti.strip());
        } catch (ParseException | JOSEException | NumberFormatException ex) {
            throw new BusinessException(UserApiCode.REFRESH_TOKEN_INVALID);
        }
    }

    /**
     * 获取访问令牌有效期（秒）
     *
     * @return 访问令牌有效期秒数
     */
    public long accessExpiresInSeconds() {
        return jwtProperties.accessTtl().toSeconds();
    }

    /**
     * 获取刷新令牌有效期
     *
     * @return 刷新令牌有效期时长
     */
    public Duration refreshTtl() {
        return jwtProperties.refreshTtl();
    }

    /**
     * 使用 HS256 算法对声明集进行签名并序列化
     *
     * @param claimsSet JWT 声明集
     * @return 签名后的 JWT 字符串
     */
    private String sign(JWTClaimsSet claimsSet) {
        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS256), claimsSet);
        try {
            signedJWT.sign(macSigner);
        } catch (JOSEException ex) {
            throw new IllegalStateException("JWT 签发失败", ex);
        }
        return signedJWT.serialize();
    }
}