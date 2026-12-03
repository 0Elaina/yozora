package com.nep.yozora.common.core.response;

import java.util.List;

public record PageResult<T>(
        List<T> items,
        long total,
        long page,
        long size) {

    public static <T> PageResult<T> empty(long page, long size) {
        return new PageResult<T>(
                List.of(),
                0L,
                page,
                size);
    }
}
