package com.nep.yozora.common.core.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PageQuery {

    public static final long DEFAULT_PAGE = 1L;
    public static final long DEFAULT_SIZE = 20L;
    public static final long MAX_SIZE = 100L;

    @Min(value = 1, message = "页码不能小于1")
    private Long page = DEFAULT_PAGE;

    @Min(value = 1, message = "每页数量不能小于1")
    @Max(value = MAX_SIZE, message = "每页条数不能超过 100")
    private Long size = DEFAULT_SIZE;

    public long resolvedPage() {
        return page == null ? DEFAULT_PAGE : page;
    }

    public long resolvedSize() {
        return size == null ? DEFAULT_SIZE : size;
    }

    public static PageQuery of(long page, long size) {
        return new PageQuery(page, size);
    }
}
