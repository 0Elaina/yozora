package com.nep.yozora.common.core.context;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.util.StringUtils;

public final class AuthHeaders {
    private AuthHeaders() {
    }

    public static final String ACCOUNT_ID = "X-Account-Id";
    public static final String ACCOUNT_TYPE = "X-Account-Type";
    public static final String ACCOUNT_ROLES = "X-Account-Roles";
    public static final String SESSION_ID = "X-Session-Id";

    public static Set<String> parseRoles(String rolesHeader) {
        if (!StringUtils.hasText(rolesHeader)) {
            return Set.of();
        }
        return Arrays.stream(rolesHeader.split(","))
                .map(String::strip)
                .filter(StringUtils::hasText)
                .collect(Collectors.toUnmodifiableSet());
    }
}
