package com.nep.yozora.common.core.context;

import java.util.Locale;

import org.springframework.util.StringUtils;

public enum AccountType {
    USER,
    ADMIN;

    public static AccountType fromHeader(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return AccountType.valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
