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

    public static String limit(String value, int max) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String trim = value.strip();
        if (trim.length() > max) {
            return trim.substring(0, max);
        }
        return trim;
    }
}
