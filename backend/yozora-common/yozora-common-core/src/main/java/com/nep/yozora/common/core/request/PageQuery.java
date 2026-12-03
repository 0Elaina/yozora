package com.nep.yozora.common.core.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PageQuery(
        @Min(value = 1, message = "页码不能小于1") Long page,
        @Min(value = 1, message = "每页数量不能小于1") @Max(value = MAX_SIZE, message = "每页条数不能超过 100") Long size) {
    public static final long DEFAULT_PAGE = 1L;
    public static final long DEFAULT_SIZE = 20L;
    public static final long MAX_SIZE = 100L;

    public PageQuery {
        page = page == null ? DEFAULT_PAGE : page;
        size = size == null ? DEFAULT_SIZE : size;
    }

    public static PageQuery of(long page, long size) {
        return new PageQuery(page, size);
    }
}
