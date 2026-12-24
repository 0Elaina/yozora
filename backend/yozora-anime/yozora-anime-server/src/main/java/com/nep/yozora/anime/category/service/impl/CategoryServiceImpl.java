package com.nep.yozora.anime.category.service.impl;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.category.constants.CategoryRedisConstants;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.dto.BatchDeleteCategoriesRequest;
import com.nep.yozora.anime.category.model.dto.BatchUpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.dto.CategoryPageQuery;
import com.nep.yozora.anime.category.model.dto.SaveCategoryRequest;
import com.nep.yozora.anime.category.model.dto.UpdateCategoryStatusRequest;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.category.model.enums.CategoryStatus;
import com.nep.yozora.anime.category.model.vo.CategoryOptionVO;
import com.nep.yozora.anime.category.model.vo.CategoryVO;
import com.nep.yozora.anime.category.service.CategoryService;
import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.common.redis.helper.RedisHelper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧分类服务实现类
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryMapper categoryMapper;
    private final RedisHelper redisHelper;
    private final AnimeCacheProperties animeCacheProperties;
    private final AnimeMapper animeMapper;
    private final AnimeEventPublisher animeEventPublisher;
    private final TransactionTemplate transactionTemplate;

    /**
     * 查询公开可用的番剧分类选项列表，优先读取缓存
     *
     * @return 番剧分类选项列表
     */
    @Override
    public List<CategoryOptionVO> listPublicCategories() {
        // 优先从 Redis 缓存获取公开分类列表
        Optional<List<CategoryOptionVO>> cached = redisHelper.getJsonList(CategoryRedisConstants.PUBLIC_LIST_KEY,
                CategoryOptionVO.class);
        if (cached.isPresent()) {
            return cached.get();
        }

        // 查询所有启用状态的分类并按排序值与 ID 升序排列
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .eq(Category::getStatus, CategoryStatus.ENABLED)
                .orderByAsc(Category::getSortOrder)
                .orderByAsc(Category::getId));
        List<CategoryOptionVO> options = categories.stream()
                .map(CategoryOptionVO::of)
                .toList();

        // 回填缓存并返回分类选项列表
        redisHelper.setJson(CategoryRedisConstants.PUBLIC_LIST_KEY, options, animeCacheProperties.taxonomyTtl());
        return options;
    }

    /**
     * 分页查询番剧分类列表
     *
     * @param query 分类分页查询参数
     * @return 分类分页结果
     */
    @Override
    public PageResult<CategoryVO> pageCategories(CategoryPageQuery query) {
        // 构建状态过滤条件
        LambdaQueryWrapper<Category> wrapper = new LambdaQueryWrapper<Category>()
                .eq(query.getStatus() != null, Category::getStatus, query.getStatus());

        // 存在关键字时按分类名称或编码模糊匹配
        if (StringUtils.hasText(query.getKeyword())) {
            String pattern = SqlUtils.toContainsLikePattern(query.getKeyword());
            wrapper.and(w -> w.apply(SqlUtils.likeSql("name"), pattern)
                    .or()
                    .apply(SqlUtils.likeSql("code"), pattern));
        }

        // 按排序值与 ID 升序排列
        wrapper.orderByAsc(Category::getSortOrder)
                .orderByAsc(Category::getId);

        // 执行分页查询并转换为视图对象
        return PageUtils.of(categoryMapper.selectPage(PageUtils.toPage(query), wrapper), CategoryVO::of);
    }

    /**
     * 新增番剧分类并清理公开分类缓存
     *
     * @param request 保存分类请求参数
     * @return 新增分类 ID 字符串
     */
    @Override
    public String createCategory(SaveCategoryRequest request) {
        // 规范化编码、名称与默认排序值
        String code = request.code().strip().toLowerCase(Locale.ROOT);
        String name = request.name().strip();
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : 0;

        // 组装分类实体并默认设置为启用状态
        Category category = new Category();
        category.setCode(code);
        category.setName(name);
        category.setSortOrder(sortOrder);
        category.setStatus(CategoryStatus.ENABLED);

        try {
            // 持久化分类记录，唯一键冲突时抛出分类已存在异常
            categoryMapper.insert(category);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.CATEGORY_ALREADY_EXISTS);
        }

        // 清理公开分类缓存并记录操作日志
        redisHelper.delete(CategoryRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端新增分类成功: operatorId={}, categoryId={}, code={}, name={}",
                AuthContext.currentAccountId(), category.getId(), code, name);
        return String.valueOf(category.getId());
    }

    /**
     * 编辑番剧分类信息并清理公开分类缓存
     *
     * @param categoryId 分类 ID
     * @param request    保存分类请求参数
     */
    @Override
    public void updateCategory(Long categoryId, SaveCategoryRequest request) {
        // 查询旧分类记录，不存在时直接返回 404
        Category existing = categoryMapper.selectById(categoryId);
        if (existing == null) {
            throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
        }

        // 规范化编码、名称与默认排序值
        String code = request.code().strip().toLowerCase(Locale.ROOT);
        String name = request.name().strip();
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : 0;

        boolean displayChanged = !Objects.equals(existing.getCode(), code) || !Objects.equals(existing.getName(), name);
        List<Long> affectedAnimeIds;
        try {
            // 在同一事务内更新分类并在编码或名称变化时写入受影响已上架番剧的 Outbox 变更事件
            affectedAnimeIds = transactionTemplate.execute(status -> {
                int updated = categoryMapper.update(null, new LambdaUpdateWrapper<Category>()
                        .eq(Category::getId, categoryId)
                        .set(Category::getCode, code)
                        .set(Category::getName, name)
                        .set(Category::getSortOrder, sortOrder)
                        .set(Category::getUpdatedAt, TimeUtils.utcNow()));
                if (updated == 0) {
                    throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
                }
                if (!displayChanged) {
                    return List.of();
                }
                List<Long> ids = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                                .select(Anime::getId)
                                .eq(Anime::getCategoryId, categoryId)
                                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED)
                                .isNull(Anime::getDeletedAt))
                        .stream()
                        .map(Anime::getId)
                        .toList();
                if (!ids.isEmpty()) {
                    animeEventPublisher.publishAnimeChanged(ids);
                }
                return ids;
            });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.CATEGORY_ALREADY_EXISTS);
        }

        // 事务提交后清理公开分类缓存与关联番剧目录缓存
        redisHelper.delete(CategoryRedisConstants.PUBLIC_LIST_KEY);
        if (affectedAnimeIds != null && !affectedAnimeIds.isEmpty()) {
            redisHelper.delete(CatalogRedisConstants.publicKeys(affectedAnimeIds));
        }
        log.info("管理端编辑分类成功: operatorId={}, categoryId={}, code={}, name={}",
                AuthContext.currentAccountId(), categoryId, code, name);
    }

    /**
     * 更新单个番剧分类状态并清理公开分类缓存
     *
     * @param categoryId 分类 ID
     * @param request    更新分类状态请求参数
     */
    @Override
    public void updateCategoryStatus(Long categoryId, UpdateCategoryStatusRequest request) {
        updateCategoryStatuses(List.of(categoryId), request.status(), true);
    }

    /**
     * 批量更新番剧分类状态，有变更时清理公开分类缓存
     *
     * @param request 批量更新分类状态请求参数
     */
    @Override
    public void batchUpdateCategoryStatus(BatchUpdateCategoryStatusRequest request) {
        updateCategoryStatuses(request.categoryIds(), request.status(), false);
    }

    /**
     * 删除单个番剧分类并清理公开分类缓存
     *
     * @param categoryId 分类 ID
     */
    @Override
    public void deleteCategory(Long categoryId) {
        deleteCategoriesByIds(List.of(categoryId), true);
    }

    /**
     * 批量删除番剧分类并清理公开分类缓存
     *
     * @param request 批量删除分类请求参数
     */
    @Override
    public void batchDeleteCategories(BatchDeleteCategoriesRequest request) {
        deleteCategoriesByIds(request.categoryIds(), false);
    }

    /**
     * 按 ID 集合更新分类启停状态并在有变更时清理公开分类缓存
     *
     * @param categoryIds   目标分类 ID 列表
     * @param targetStatus  目标状态
     * @param requireExists 是否要求目标分类必须存在
     */
    private void updateCategoryStatuses(List<Long> categoryIds, CategoryStatus targetStatus, boolean requireExists) {
        List<Long> distinctIds = categoryIds.stream().distinct().toList();
        if (requireExists && !categoryMapper.exists(new LambdaQueryWrapper<Category>().in(Category::getId, distinctIds))) {
            throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
        }

        // 仅更新状态发生变化的分类记录
        int updated = categoryMapper.update(null, new LambdaUpdateWrapper<Category>()
                .in(Category::getId, distinctIds)
                .ne(Category::getStatus, targetStatus)
                .set(Category::getStatus, targetStatus)
                .set(Category::getUpdatedAt, TimeUtils.utcNow()));
        if (updated > 0) {
            redisHelper.delete(CategoryRedisConstants.PUBLIC_LIST_KEY);
        }

        log.info("管理端更新分类状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }

    /**
     * 按 ID 集合校验无番剧引用后删除分类并清理公开分类缓存
     *
     * @param categoryIds   待删除分类 ID 列表
     * @param requireExists 是否要求目标分类必须存在
     */
    private void deleteCategoriesByIds(List<Long> categoryIds, boolean requireExists) {
        // 去重并校验分类是否仍被有效番剧引用
        List<Long> distinctIds = categoryIds.stream().distinct().toList();
        boolean inUse = animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .in(Anime::getCategoryId, distinctIds)
                .isNull(Anime::getDeletedAt));
        if (inUse) {
            throw new BusinessException(AnimeApiCode.CATEGORY_IN_USE);
        }

        // 删除目标分类，单条删除未命中时抛出不存在异常
        int deleted = categoryMapper.deleteByIds(distinctIds);
        if (requireExists && deleted == 0) {
            throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
        }

        // 存在实际删除记录时清理公开分类缓存
        if (deleted > 0) {
            redisHelper.delete(CategoryRedisConstants.PUBLIC_LIST_KEY);
        }

        log.info("管理端删除分类完成: operatorId={}, requestedCount={}, deletedCount={}",
                AuthContext.currentAccountId(), distinctIds.size(), deleted);
    }
}