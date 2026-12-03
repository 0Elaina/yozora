package com.nep.yozora.common.core.context;

import java.util.Set;

import org.springframework.util.StringUtils;

public record AuthAccount(
        Long accountId,
        AccountType accountType,
        Set<String> roles) {
    public AuthAccount {
        if (roles == null || roles.isEmpty()) {
            roles = Set.of();
        } else {
            roles = Set.copyOf(roles);
        }
    }

    public boolean isUserAccount() {
        return accountType == AccountType.USER;
    }

    public boolean isAdminAccount() {
        return accountType == AccountType.ADMIN;
    }

    public boolean hasRole(String role) {
        if (!StringUtils.hasText(role)) {
            return false;
        }
        return roles.contains(role.strip());
    }
}
