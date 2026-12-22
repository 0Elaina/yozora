package com.nep.yozora.common.core.context;

import org.springframework.util.StringUtils;

public final class AuthHeaders {
    private AuthHeaders() {
    }

    public static final String ACCOUNT_ID = "X-Account-Id";
    public static final String ACCOUNT_TYPE = "X-Account-Type";
    public static final String ACCOUNT_ROLE = "X-Account-Role";
    public static final String SESSION_ID = "X-Session-Id";
    public static final String INTERNAL_TOKEN = "X-Internal-Token";

    public static String normalizeRole(String roleHeader) {
        return StringUtils.hasText(roleHeader) ? roleHeader.strip() : null;
    }
}
