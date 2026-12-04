package com.nep.yozora.common.core.utils;

import org.springframework.util.StringUtils;

public final class SqlUtils {
    private SqlUtils() {
    }

    private static final String LIKE_SQL_TEMPLATE = "%s LIKE {0} ESCAPE '!'";

    public static String escapeLike(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return "";
        }
        return keyword.strip().replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }

    public static String toContainsLikePattern(String keyword) {
        return "%" + escapeLike(keyword) + "%";
    }

    public static String likeSql(String column) {
        return LIKE_SQL_TEMPLATE.formatted(column);
    }

}
