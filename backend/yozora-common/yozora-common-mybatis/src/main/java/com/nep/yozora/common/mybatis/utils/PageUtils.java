package com.nep.yozora.common.mybatis.utils;

import java.util.List;
import java.util.function.Function;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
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

    /**
     * 构造仅限制查询条数且不统计总数的分页对象
     *
     * @param <T>  实体类型
     * @param size 最大查询条数
     * @return 分页查询对象
     */
    public static <T> Page<T> limit(long size) {
        if (size <= 0) {
            throw new IllegalArgumentException("查询条数必须大于 0");
        }
        // 仅查询第一页指定条数，并关闭 count 查询
        return Page.of(1L, size, false);
    }

    /**
     * 按指定上限条数执行条件查询
     *
     * @param <T>     实体类型
     * @param mapper  持久层基础映射器
     * @param wrapper 查询条件包装器
     * @param limit   最大查询条数
     * @return 符合条件的记录列表，无匹配数据时返回不可变空列表
     */
    public static <T> List<T> selectLimit(BaseMapper<T> mapper, Wrapper<T> wrapper, long limit) {
        // 映射器为空或限制条数无效时直接返回空列表
        if (mapper == null || limit <= 0L) {
            return List.of();
        }
        // 通过分页对象执行限流查询并兜底空结果
        List<T> records = mapper.selectPage(limit(limit), wrapper).getRecords();
        return records == null || records.isEmpty() ? List.of() : records;
    }
}