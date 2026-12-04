package com.nep.yozora.common.mybatis.utils;

import java.util.List;
import java.util.function.Function;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;

/**
 * 分页结果转换工具类
 */
public final class PageUtils {

    private PageUtils() {
    }

    /**
     * 将 MyBatis-Plus 分页对象转换为统一分页结果
     *
     * @param <T>  记录类型
     * @param page 分页对象
     * @return 统一分页结果
     */
    public static <T> PageResult<T> of(IPage<T> page) {
        // 分页对象为空时返回空分页结果
        if (page == null) {
            return PageResult.empty(1L, 0L);
        }
        // 拷贝为不可变列表防止外部修改
        List<T> records = page.getRecords();
        List<T> items = records == null || records.isEmpty() ? List.of() : List.copyOf(records);
        return new PageResult<>(
                items,
                page.getTotal(),
                page.getCurrent(),
                page.getSize());
    }

    /**
     * 将 MyBatis-Plus 分页对象转换并映射记录类型
     *
     * @param <T>    原始记录类型
     * @param <R>    目标记录类型
     * @param page   分页对象
     * @param mapper 记录转换函数
     * @return 转换后的统一分页结果
     */
    public static <T, R> PageResult<R> of(IPage<T> page, Function<T, R> mapper) {
        // 分页对象为空时返回空分页结果
        if (page == null) {
            return PageResult.empty(1L, 0L);
        }

        // 无记录时直接返回空列表并保留分页元数据
        List<T> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(
                    List.of(),
                    page.getTotal(),
                    page.getCurrent(),
                    page.getSize());
        }

        // 映射每条记录为目标类型
        List<R> items = records.stream().map(mapper).toList();
        return new PageResult<>(
                items,
                page.getTotal(),
                page.getCurrent(),
                page.getSize());
    }

    /**
     * 将分页查询参数转换为 MyBatis-Plus 分页对象
     *
     * @param query 分页查询参数
     * @return MyBatis-Plus 分页对象
     */
    public static <T> Page<T> toPage(PageQuery query) {
        if (query == null) {
            return Page.of(PageQuery.DEFAULT_PAGE, PageQuery.DEFAULT_SIZE);
        }
        return Page.of(query.resolvedPage(), query.resolvedSize());
    }
}