package com.nep.yozora.common.core.context;

import org.springframework.util.StringUtils;

public record AuthAccount(
        Long accountId,
        AccountType accountType,
        String role) {
    public AuthAccount {
        role = StringUtils.hasText(role) ? role.strip() : null;
    }

    public boolean isUserAccount() {
        return accountType == AccountType.USER;
    }

    public boolean isAdminAccount() {
        return accountType == AccountType.ADMIN;
    }

    public boolean hasRole(String expectedRole) {
        if (!StringUtils.hasText(expectedRole)) {
            return false;
        }
        return expectedRole.strip().equals(role);
    }
}
