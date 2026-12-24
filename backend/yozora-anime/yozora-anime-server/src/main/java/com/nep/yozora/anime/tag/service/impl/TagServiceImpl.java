package com.nep.yozora.anime.tag.service.impl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.tag.constants.TagRedisConstants;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.dto.BatchCreateTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchDeleteTagsRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.BatchUpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.dto.SaveTagRequest;
import com.nep.yozora.anime.tag.model.dto.TagPageQuery;
import com.nep.yozora.anime.tag.model.dto.UpdateTagFeaturedRequest;
import com.nep.yozora.anime.tag.model.dto.UpdateTagStatusRequest;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;
import com.nep.yozora.anime.tag.model.vo.BatchCreateTagsVO;
import com.nep.yozora.anime.tag.model.vo.TagOptionVO;
import com.nep.yozora.anime.tag.model.vo.TagVO;
import com.nep.yozora.anime.tag.service.TagService;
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
 * 番剧标签服务实现类
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TagServiceImpl implements TagService {

    private final TagMapper tagMapper;
    private final AnimeTagMapper animeTagMapper;
    private final RedisHelper redisHelper;
    private final AnimeCacheProperties animeCacheProperties;
    private final TransactionTemplate transactionTemplate;
    private final AnimeEventPublisher animeEventPublisher;

    /**
     * 查询公开可用的番剧标签选项列表，支持按推荐状态过滤并优先读取缓存
     *
     * @param featured 是否仅查询推荐标签，为空时返回全部启用标签
     * @return 番剧标签选项列表
     */
    @Override
    public List<TagOptionVO> listPublicTags(Boolean featured) {
        // 优先从 Redis 缓存获取全量公开标签，未命中时查库并回填缓存
        Optional<List<TagOptionVO>> cached = redisHelper.getJsonList(TagRedisConstants.PUBLIC_LIST_KEY, TagOptionVO.class);
        List<TagOptionVO> allOptions;
        if (cached.isPresent()) {
            allOptions = cached.get();
        } else {
            List<Tag> tags = tagMapper.selectList(new LambdaQueryWrapper<Tag>()
                    .eq(Tag::getStatus, TagStatus.ENABLED)
                    .orderByDesc(Tag::getFeatured)
                    .orderByAsc(Tag::getSortOrder)
                    .orderByAsc(Tag::getId));
            allOptions = tags.stream()
                    .map(TagOptionVO::of)
                    .toList();
            redisHelper.setJson(TagRedisConstants.PUBLIC_LIST_KEY, allOptions, animeCacheProperties.taxonomyTtl());
        }

        // 未指定推荐筛选条件时返回全量，否则按推荐状态过滤
        if (featured == null) {
            return allOptions;
        }
        return allOptions.stream()
                .filter(option -> featured.equals(option.featured()))
                .toList();
    }

    /**
     * 分页查询番剧标签列表
     *
     * @param query 标签分页查询参数
     * @return 标签分页结果
     */
    @Override
    public PageResult<TagVO> pageTags(TagPageQuery query) {
        // 构建状态与推荐标识过滤条件
        LambdaQueryWrapper<Tag> wrapper = new LambdaQueryWrapper<Tag>()
                .eq(query.getStatus() != null, Tag::getStatus, query.getStatus())
                .eq(query.getFeatured() != null, Tag::getFeatured, query.getFeatured());

        // 存在关键字时按标签名称模糊匹配
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.apply(SqlUtils.likeSql("name"), SqlUtils.toContainsLikePattern(query.getKeyword()));
        }

        // 按推荐降序、排序值升序与 ID 升序排列
        wrapper.orderByDesc(Tag::getFeatured)
                .orderByAsc(Tag::getSortOrder)
                .orderByAsc(Tag::getId);

        // 执行分页查询并转换为视图对象
        return PageUtils.of(tagMapper.selectPage(PageUtils.toPage(query), wrapper), TagVO::of);
    }

    /**
     * 新增单个番剧标签并清理公开标签缓存
     *
     * @param request 保存标签请求参数
     * @return 新增标签 ID 字符串
     */
    @Override
    public String createTag(SaveTagRequest request) {
        // 清洗标签名称并设置默认推荐状态与排序值
        String name = request.name().strip();
        boolean featured = Boolean.TRUE.equals(request.featured());
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : 0;

        // 组装标签实体并默认设置为启用状态
        Tag tag = new Tag();
        tag.setName(name);
        tag.setFeatured(featured);
        tag.setSortOrder(sortOrder);
        tag.setStatus(TagStatus.ENABLED);

        try {
            // 持久化标签记录，唯一键冲突时抛出名称已存在异常
            tagMapper.insert(tag);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.TAG_NAME_ALREADY_EXISTS);
        }

        // 清理公开标签缓存并记录操作日志
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端新增标签成功: operatorId={}, tagId={}, name={}, featured={}",
                AuthContext.currentAccountId(), tag.getId(), name, featured);
        return String.valueOf(tag.getId());
    }

    /**
     * 批量新增番剧标签，自动跳过请求内重复及库中已存在的标签名
     *
     * @param request 批量新增标签请求参数
     * @return 批量创建结果，包含成功数量与跳过的名称列表
     */
    @Override
    public BatchCreateTagsVO batchCreateTags(BatchCreateTagsRequest request) {
        // 按小写名称对入参去重，重复项记入跳过列表
        Map<String, String> uniqueByLower = new LinkedHashMap<>();
        List<String> skippedNames = new ArrayList<>();

        for (String rawName : request.names()) {
            String trimmed = rawName.strip();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (uniqueByLower.putIfAbsent(lower, trimmed) != null) {
                skippedNames.add(trimmed);
            }
        }

        // 查询库中已存在的小写标签名，过滤后构造待插入实体列表
        Set<String> existingLowers = new HashSet<>(tagMapper.selectExistingLowerNames(uniqueByLower.keySet()));
        List<Tag> toInsert = new ArrayList<>();
        for (Map.Entry<String, String> entry : uniqueByLower.entrySet()) {
            if (existingLowers.contains(entry.getKey())) {
                skippedNames.add(entry.getValue());
                continue;
            }
            Tag tag = new Tag();
            tag.setName(entry.getValue());
            tag.setFeatured(false);
            tag.setSortOrder(0);
            tag.setStatus(TagStatus.ENABLED);
            toInsert.add(tag);
        }

        // 存在待插入记录时在事务内批量落库，提交后再清理公开标签缓存
        if (!toInsert.isEmpty()) {
            try {
                transactionTemplate.executeWithoutResult(status -> tagMapper.insert(toInsert));
            } catch (DuplicateKeyException ex) {
                throw new BusinessException(AnimeApiCode.TAG_NAME_ALREADY_EXISTS);
            }
            redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        }

        // 记录批量新增操作日志并返回统计结果
        log.info("管理端批量新增标签完成: operatorId={}, requestedCount={}, createdCount={}, skippedCount={}",
                AuthContext.currentAccountId(), request.names().size(), toInsert.size(), skippedNames.size());
        return new BatchCreateTagsVO(toInsert.size(), skippedNames);
    }

    /**
     * 编辑番剧标签信息并清理公开标签缓存
     *
     * @param tagId   标签 ID
     * @param request 保存标签请求参数
     */
    @Override
    public void updateTag(Long tagId, SaveTagRequest request) {
        // 清洗标签名称并设置默认推荐状态与排序值
        String name = request.name().strip();
        boolean featured = Boolean.TRUE.equals(request.featured());
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : 0;

        List<Long> boundAnimeIds;
        try {
            // 事务内更新标签基础信息并同步写入关联番剧变更 Outbox 事件
            boundAnimeIds = transactionTemplate.execute(status -> {
                int updated = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                        .eq(Tag::getId, tagId)
                        .set(Tag::getName, name)
                        .set(Tag::getFeatured, featured)
                        .set(Tag::getSortOrder, sortOrder)
                        .set(Tag::getUpdatedAt, TimeUtils.utcNow()));
                if (updated == 0) {
                    throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
                }
                List<Long> animeIds = findBoundAnimeIds(List.of(tagId));
                if (!animeIds.isEmpty()) {
                    animeEventPublisher.publishAnimeChanged(animeIds);
                }
                return animeIds;
            });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.TAG_NAME_ALREADY_EXISTS);
        }

        // 事务提交后清理公开标签缓存与关联番剧目录缓存
        evictTagAndAnimeCaches(boundAnimeIds);
        log.info("管理端编辑标签成功: operatorId={}, tagId={}, name={}, featured={}",
                AuthContext.currentAccountId(), tagId, name, featured);
    }

    /**
     * 更新单个番剧标签状态并清理公开标签及目录缓存
     *
     * @param tagId   标签 ID
     * @param request 更新标签状态请求参数
     */
    @Override
    public void updateTagStatus(Long tagId, UpdateTagStatusRequest request) {
        updateTagStatuses(List.of(tagId), request.status(), true);
    }

    /**
     * 批量更新番剧标签状态，有变更时清理公开标签及目录缓存
     *
     * @param request 批量更新标签状态请求参数
     */
    @Override
    public void batchUpdateTagStatus(BatchUpdateTagStatusRequest request) {
        updateTagStatuses(request.tagIds(), request.status(), false);
    }

    /**
     * 更新单个番剧标签的推荐状态并清理公开标签及目录缓存
     *
     * @param tagId   标签 ID
     * @param request 更新标签推荐状态请求参数
     */
    @Override
    public void updateTagFeatured(Long tagId, UpdateTagFeaturedRequest request) {
        updateTagsFeatured(List.of(tagId), Boolean.TRUE.equals(request.featured()), true);
    }

    /**
     * 批量更新番剧标签的推荐状态，有变更时清理公开标签及目录缓存
     *
     * @param request 批量更新标签推荐状态请求参数
     */
    @Override
    public void batchUpdateTagFeatured(BatchUpdateTagFeaturedRequest request) {
        updateTagsFeatured(request.tagIds(), Boolean.TRUE.equals(request.featured()), false);
    }

    /**
     * 删除单个番剧标签，同步解绑番剧标签关联并清理公开标签及目录缓存
     *
     * @param tagId 标签 ID
     */
    @Override
    public void deleteTag(Long tagId) {
        deleteTagsByIds(List.of(tagId), true);
    }

    /**
     * 批量删除番剧标签，同步解绑番剧标签关联并在有删除记录时清理公开标签及目录缓存
     *
     * @param request 批量删除标签请求参数
     */
    @Override
    public void batchDeleteTags(BatchDeleteTagsRequest request) {
        deleteTagsByIds(request.tagIds(), false);
    }

    /**
     * 按 ID 集合更新标签启停状态并联动清理缓存
     *
     * @param tagIds        目标标签 ID 列表
     * @param targetStatus  目标状态
     * @param requireExists 是否要求目标标签必须存在
     */
    private void updateTagStatuses(List<Long> tagIds, TagStatus targetStatus, boolean requireExists) {
        List<Long> distinctIds = tagIds.stream().distinct().toList();
        if (requireExists && !tagMapper.exists(new LambdaQueryWrapper<Tag>().in(Tag::getId, distinctIds))) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        List<Long> boundAnimeIds = new ArrayList<>();
        Integer updatedResult = transactionTemplate.execute(status -> {
            boundAnimeIds.clear();
            int count = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                    .in(Tag::getId, distinctIds)
                    .ne(Tag::getStatus, targetStatus)
                    .set(Tag::getStatus, targetStatus)
                    .set(Tag::getUpdatedAt, TimeUtils.utcNow()));
            if (count > 0) {
                boundAnimeIds.addAll(findBoundAnimeIds(distinctIds));
                if (!boundAnimeIds.isEmpty()) {
                    animeEventPublisher.publishAnimeChanged(boundAnimeIds);
                }
            }
            return count;
        });
        int updated = updatedResult != null ? updatedResult : 0;
        if (updated > 0) {
            evictTagAndAnimeCaches(boundAnimeIds);
        }

        log.info("管理端更新标签状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }

    /**
     * 按 ID 集合更新标签推荐展示标记并联动清理缓存
     *
     * @param tagIds         目标标签 ID 列表
     * @param targetFeatured 目标推荐展示标记
     * @param requireExists  是否要求目标标签必须存在
     */
    private void updateTagsFeatured(List<Long> tagIds, boolean targetFeatured, boolean requireExists) {
        List<Long> distinctIds = tagIds.stream().distinct().toList();
        if (requireExists && !tagMapper.exists(new LambdaQueryWrapper<Tag>().in(Tag::getId, distinctIds))) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        List<Long> boundAnimeIds = new ArrayList<>();
        Integer updatedResult = transactionTemplate.execute(status -> {
            boundAnimeIds.clear();
            int count = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                    .in(Tag::getId, distinctIds)
                    .ne(Tag::getFeatured, targetFeatured)
                    .set(Tag::getFeatured, targetFeatured)
                    .set(Tag::getUpdatedAt, TimeUtils.utcNow()));
            if (count > 0) {
                boundAnimeIds.addAll(findBoundAnimeIds(distinctIds));
                if (!boundAnimeIds.isEmpty()) {
                    animeEventPublisher.publishAnimeChanged(boundAnimeIds);
                }
            }
            return count;
        });
        int updated = updatedResult != null ? updatedResult : 0;
        if (updated > 0) {
            evictTagAndAnimeCaches(boundAnimeIds);
        }

        log.info("管理端更新标签推荐状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetFeatured={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetFeatured);
    }

    /**
     * 按 ID 集合删除标签、解绑番剧关联并联动清理缓存
     *
     * @param tagIds        待删除标签 ID 列表
     * @param requireExists 是否要求目标标签必须存在
     */
    private void deleteTagsByIds(List<Long> tagIds, boolean requireExists) {
        List<Long> distinctIds = tagIds.stream().distinct().toList();
        List<Long> boundAnimeIds = new ArrayList<>();

        // 在事务内删除标签、解绑关联并同步写入受影响番剧的 Outbox 变更事件
        Integer deleted = transactionTemplate.execute(status -> {
            boundAnimeIds.clear();
            int count = tagMapper.deleteByIds(distinctIds);
            if (count > 0) {
                boundAnimeIds.addAll(findBoundAnimeIds(distinctIds));
                if (!boundAnimeIds.isEmpty()) {
                    animeTagMapper.delete(new LambdaQueryWrapper<AnimeTag>()
                            .in(AnimeTag::getTagId, distinctIds));
                    animeEventPublisher.publishAnimeChanged(boundAnimeIds);
                }
            }
            return count;
        });

        int deletedCount = deleted == null ? 0 : deleted;
        if (requireExists && deletedCount == 0) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        // 事务提交后存在实际删除时清理公开标签与关联番剧目录缓存
        if (deletedCount > 0) {
            evictTagAndAnimeCaches(boundAnimeIds);
        }

        log.info("管理端删除标签完成: operatorId={}, requestedCount={}, deletedCount={}",
                AuthContext.currentAccountId(), distinctIds.size(), deletedCount);
    }

    /**
     * 查询绑定了指定标签集合的去重番剧 ID 列表
     *
     * @param tagIds 标签 ID 集合
     * @return 去重后的番剧 ID 列表
     */
    private List<Long> findBoundAnimeIds(Collection<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        return animeTagMapper.selectList(new LambdaQueryWrapper<AnimeTag>()
                        .select(AnimeTag::getAnimeId)
                        .in(AnimeTag::getTagId, tagIds))
                .stream()
                .map(AnimeTag::getAnimeId)
                .distinct()
                .toList();
    }

    /**
     * 清理公开标签与受影响番剧的放送日历及详情缓存
     *
     * @param animeIds 受影响的番剧 ID 集合
     */
    private void evictTagAndAnimeCaches(Collection<Long> animeIds) {
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        if (animeIds != null && !animeIds.isEmpty()) {
            redisHelper.delete(CatalogRedisConstants.publicKeys(animeIds));
        }
    }
}