package com.nep.yozora.common.core.context;

/**
 * JWT 载荷声明常量定义（供认证服务签发与网关无状态验签共享）
 */
public final class JwtClaims {

    private JwtClaims() {
    }

    public static final String TOKEN_TYPE = "token_type";
    public static final String ACCOUNT_TYPE = "account_type";
    public static final String ROLES = "roles";
    public static final String SESSION_ID = "sid";

    public static final String TOKEN_TYPE_ACCESS = "ACCESS";
    public static final String TOKEN_TYPE_REFRESH = "REFRESH";
}
