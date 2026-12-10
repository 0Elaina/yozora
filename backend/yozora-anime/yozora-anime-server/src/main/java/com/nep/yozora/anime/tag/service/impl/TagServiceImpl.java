package com.nep.yozora.anime.tag.service.impl;

import java.util.ArrayList;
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
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.config.properties.AnimeCacheProperties;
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

        int updated;
        try {
            // 更新标签基础信息与更新时间，唯一键冲突时抛出名称已存在异常
            updated = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                    .eq(Tag::getId, tagId)
                    .set(Tag::getName, name)
                    .set(Tag::getFeatured, featured)
                    .set(Tag::getSortOrder, sortOrder)
                    .set(Tag::getUpdatedAt, TimeUtils.utcNow()));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.TAG_NAME_ALREADY_EXISTS);
        }

        // 未命中任何记录时抛出标签不存在异常
        if (updated == 0) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        // 清理公开标签缓存并记录操作日志
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端编辑标签成功: operatorId={}, tagId={}, name={}, featured={}",
                AuthContext.currentAccountId(), tagId, name, featured);
    }

    /**
     * 更新单个番剧标签状态并清理公开标签缓存
     *
     * @param tagId   标签 ID
     * @param request 更新标签状态请求参数
     */
    @Override
    public void updateTagStatus(Long tagId, UpdateTagStatusRequest request) {
        // 查询标签记录，不存在时抛出异常
        Tag tag = tagMapper.selectById(tagId);
        if (tag == null) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        // 目标状态与当前状态一致时直接跳过更新
        TagStatus targetStatus = request.status();
        if (tag.getStatus() == targetStatus) {
            log.debug("标签状态未发生变化，跳过更新: tagId={}, status={}", tagId, targetStatus);
            return;
        }

        // 更新标签状态与更新时间
        tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                .eq(Tag::getId, tagId)
                .set(Tag::getStatus, targetStatus)
                .set(Tag::getUpdatedAt, TimeUtils.utcNow()));

        // 清理公开标签缓存并记录操作日志
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端更新标签状态成功: operatorId={}, tagId={}, oldStatus={}, newStatus={}",
                AuthContext.currentAccountId(), tagId, tag.getStatus(), targetStatus);
    }

    /**
     * 批量更新番剧标签状态，有变更时清理公开标签缓存
     *
     * @param request 批量更新标签状态请求参数
     */
    @Override
    public void batchUpdateTagStatus(BatchUpdateTagStatusRequest request) {
        // 提取目标状态并对标签 ID 列表去重
        TagStatus targetStatus = request.status();
        List<Long> distinctIds = request.tagIds().stream().distinct().toList();

        // 批量更新状态发生变更的标签记录
        int updated = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                .in(Tag::getId, distinctIds)
                .ne(Tag::getStatus, targetStatus)
                .set(Tag::getStatus, targetStatus)
                .set(Tag::getUpdatedAt, TimeUtils.utcNow()));

        // 存在实际更新记录时清理公开标签缓存
        if (updated > 0) {
            redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        }

        // 记录批量更新状态的操作日志
        log.info("管理端批量更新标签状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetStatus={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetStatus);
    }

    /**
     * 更新单个番剧标签的推荐状态并清理公开标签缓存
     *
     * @param tagId   标签 ID
     * @param request 更新标签推荐状态请求参数
     */
    @Override
    public void updateTagFeatured(Long tagId, UpdateTagFeaturedRequest request) {
        // 查询标签记录，不存在时抛出异常
        Tag tag = tagMapper.selectById(tagId);
        if (tag == null) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        // 目标推荐状态与当前状态一致时直接跳过更新
        Boolean targetFeatured = request.featured();
        if (targetFeatured.equals(tag.getFeatured())) {
            log.debug("标签推荐状态未发生变化，跳过更新: tagId={}, featured={}", tagId, targetFeatured);
            return;
        }

        // 更新标签推荐状态与更新时间
        tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                .eq(Tag::getId, tagId)
                .set(Tag::getFeatured, targetFeatured)
                .set(Tag::getUpdatedAt, TimeUtils.utcNow()));

        // 清理公开标签缓存并记录操作日志
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端更新标签推荐状态成功: operatorId={}, tagId={}, oldFeatured={}, newFeatured={}",
                AuthContext.currentAccountId(), tagId, tag.getFeatured(), targetFeatured);
    }

    /**
     * 批量更新番剧标签的推荐状态，有变更时清理公开标签缓存
     *
     * @param request 批量更新标签推荐状态请求参数
     */
    @Override
    public void batchUpdateTagFeatured(BatchUpdateTagFeaturedRequest request) {
        // 提取目标推荐状态并对标签 ID 列表去重
        Boolean targetFeatured = request.featured();
        List<Long> distinctIds = request.tagIds().stream().distinct().toList();

        // 批量更新推荐状态发生变更的标签记录
        int updated = tagMapper.update(null, new LambdaUpdateWrapper<Tag>()
                .in(Tag::getId, distinctIds)
                .ne(Tag::getFeatured, targetFeatured)
                .set(Tag::getFeatured, targetFeatured)
                .set(Tag::getUpdatedAt, TimeUtils.utcNow()));

        // 存在实际更新记录时清理公开标签缓存
        if (updated > 0) {
            redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        }

        // 记录批量更新推荐状态的操作日志
        log.info("管理端批量更新标签推荐状态完成: operatorId={}, requestedCount={}, updatedCount={}, targetFeatured={}",
                AuthContext.currentAccountId(), distinctIds.size(), updated, targetFeatured);
    }

    /**
     * 删除单个番剧标签，同步解绑番剧标签关联并清理公开标签缓存
     *
     * @param tagId 标签 ID
     */
    @Override
    public void deleteTag(Long tagId) {
        // 在事务内删除标签并同步解绑该标签的全部番剧关联
        Integer deleted = transactionTemplate.execute(status -> {
            int count = tagMapper.deleteById(tagId);
            if (count > 0) {
                animeTagMapper.delete(new LambdaQueryWrapper<AnimeTag>()
                        .eq(AnimeTag::getTagId, tagId));
            }
            return count;
        });

        // 目标标签不存在时抛出异常
        if (deleted == null || deleted == 0) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }

        // 事务提交后清理公开标签缓存并记录操作日志
        redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        log.info("管理端删除标签成功: operatorId={}, tagId={}", AuthContext.currentAccountId(), tagId);
    }

    /**
     * 批量删除番剧标签，同步解绑番剧标签关联并在有删除记录时清理公开标签缓存
     *
     * @param request 批量删除标签请求参数
     */
    @Override
    public void batchDeleteTags(BatchDeleteTagsRequest request) {
        // 去重后在事务内批量删除标签并同步解绑对应的番剧关联
        List<Long> distinctIds = request.tagIds().stream().distinct().toList();
        Integer deleted = transactionTemplate.execute(status -> {
            int count = tagMapper.deleteByIds(distinctIds);
            if (count > 0) {
                animeTagMapper.delete(new LambdaQueryWrapper<AnimeTag>()
                        .in(AnimeTag::getTagId, distinctIds));
            }
            return count;
        });

        // 事务提交后存在实际删除记录时清理公开标签缓存
        int deletedCount = deleted == null ? 0 : deleted;
        if (deletedCount > 0) {
            redisHelper.delete(TagRedisConstants.PUBLIC_LIST_KEY);
        }

        // 记录批量删除标签的操作日志
        log.info("管理端批量删除标签完成: operatorId={}, requestedCount={}, deletedCount={}",
                AuthContext.currentAccountId(), distinctIds.size(), deletedCount);
    }
}