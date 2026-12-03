package com.nep.yozora.common.core.context;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;

/**
 * 当前请求认证上下文（仅用于 Servlet 业务服务，禁止在 WebFlux 网关中使用）
 */
public final class AuthContext {

    private static final ThreadLocal<AuthAccount> HOLDER = new ThreadLocal<>();

    private AuthContext() {
    }

    public static void set(AuthAccount account) {
        if (account == null) {
            HOLDER.remove();
        } else {
            HOLDER.set(account);
        }
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static AuthAccount currentAccount() {
        return HOLDER.get();
    }

    public static Long currentAccountId() {
        AuthAccount account = HOLDER.get();
        return account != null ? account.accountId() : null;
    }

    public static AuthAccount requireAccount() {
        AuthAccount account = HOLDER.get();
        if (account == null) {
            throw new BusinessException(ApiCode.UNAUTHORIZED);
        }
        return account;
    }

    public static Long requireAccountId() {
        return requireAccount().accountId();
    }

    public static AuthAccount requireAccountType(AccountType expectedType) {
        AuthAccount account = requireAccount();
        if (account.accountType() != expectedType) {
            throw new BusinessException(ApiCode.FORBIDDEN);
        }
        return account;
    }

    public static AuthAccount requireUser() {
        return requireAccountType(AccountType.USER);
    }

    public static AuthAccount requireAdmin() {
        return requireAccountType(AccountType.ADMIN);
    }

    public static AuthAccount requireRole(String role) {
        AuthAccount account = requireAccount();
        if (!account.hasRole(role)) {
            throw new BusinessException(ApiCode.FORBIDDEN);
        }
        return account;
    }
}
