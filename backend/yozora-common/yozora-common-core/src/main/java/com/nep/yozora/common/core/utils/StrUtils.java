package com.nep.yozora.common.core.utils;

import java.util.Locale;

import org.springframework.util.StringUtils;

public final class StrUtils {
    private StrUtils() {
    }

    public static String stripToNull(String value) {
        return StringUtils.hasText(value) ? value.strip() : null;
    }

    public static String toLower(String value) {
        return StringUtils.hasText(value) ? value.toLowerCase(Locale.ROOT) : null;
    }
}
