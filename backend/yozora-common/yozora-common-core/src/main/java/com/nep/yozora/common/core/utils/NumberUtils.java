package com.nep.yozora.common.core.utils;

import java.math.BigDecimal;

public final class NumberUtils {
    private NumberUtils() {
    }

    public static boolean isPositive(Number value) {
        return value != null && new BigDecimal(value.toString()).compareTo(BigDecimal.ZERO) > 0;
    }

    public static boolean isNegative(Number value) {
        return value != null && new BigDecimal(value.toString()).compareTo(BigDecimal.ZERO) < 0;
    }
}
