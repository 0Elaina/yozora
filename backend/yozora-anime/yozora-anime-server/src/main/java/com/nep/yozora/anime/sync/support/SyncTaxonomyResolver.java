package com.nep.yozora.anime.sync.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.category.model.enums.CategoryStatus;
import com.nep.yozora.anime.common.config.properties.AnimeSyncProperties;
import com.nep.yozora.anime.sync.provider.model.ExternalTagItem;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.dto.BatchCreateTagsRequest;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.anime.tag.model.enums.TagStatus;
import com.nep.yozora.anime.tag.service.TagService;
import com.nep.yozora.common.core.exception.BusinessException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 外部番剧分类与标签解析协作者
 * 分类支持显式指定或按 platform 映射启用分类；标签默认仅匹配已有启用字典，开启自动创建时直接复用 TagService.batchCreateTags
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SyncTaxonomyResolver {

    private static final int MAX_ANIME_TAGS = 20;
    private static final Pattern PURE_YEAR_OR_MONTH_PATTERN = Pattern.compile(
            "^\\d{4}(年(\\d{1,2}月)?)?$|^\\d{1,2}月$");
    private static final Set<String> NOISE_TAGS = Set.of(
            "tv", "ova", "oad", "web", "剧场版", "动画", "动画电影", "日本", "日本动画",
            "中国", "国产", "国产动画", "欧美", "未确定", "完结", "连载中", "新番");

    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;
    private final TagService tagService;
    private final AnimeSyncProperties syncProperties;

    /**
     * 解析目标主分类 ID（优先采用显式指定，缺省按 platform 映射启用分类）
     */
    public Long resolveCategoryId(Long explicitCategoryId, String platform) {
        if (explicitCategoryId != null) {
            if (!categoryMapper.exists(new LambdaQueryWrapper<Category>()
                    .eq(Category::getId, explicitCategoryId))) {
                throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
            }
            return explicitCategoryId;
        }

        String mappedCode = syncProperties.resolveCategoryCode(platform);
        Category category = categoryMapper.selectOne(new LambdaQueryWrapper<Category>()
                .eq(Category::getCode, mappedCode)
                .eq(Category::getStatus, CategoryStatus.ENABLED));
        if (category == null && !mappedCode.equals(syncProperties.defaultCategoryCode())) {
            category = categoryMapper.selectOne(new LambdaQueryWrapper<Category>()
                    .eq(Category::getCode, syncProperties.defaultCategoryCode())
                    .eq(Category::getStatus, CategoryStatus.ENABLED));
        }
        if (category == null) {
            throw new BusinessException(AnimeApiCode.SYNC_CATEGORY_UNRESOLVED,
                    "未能自动匹配到编码为 " + mappedCode + " 的启用分类，请手动指定分类");
        }
        return category.getId();
    }

    /**
     * 预览阶段查询本地已有启用标签中命中的标签名称列表
     */
    public List<String> findMatchedLocalTagNames(List<ExternalTagItem> externalTags) {
        if (externalTags == null || externalTags.isEmpty()) {
            return List.of();
        }
        Map<String, Tag> enabledByLower = loadAllTagsByLowerName(true);
        List<String> matched = new ArrayList<>();
        Set<Long> seenIds = new LinkedHashSet<>();
        for (ExternalTagItem ext : sortByVotesDesc(externalTags)) {
            Tag local = enabledByLower.get(ext.name().strip().toLowerCase(Locale.ROOT));
            if (local != null && seenIds.add(local.getId())) {
                matched.add(local.getName());
                if (matched.size() >= MAX_ANIME_TAGS) {
                    break;
                }
            }
        }
        return matched;
    }

    /**
     * 解析并按需受控批量创建本地标签，返回待绑定标签 ID 列表（应在番剧主事务外执行）
     */
    public List<Long> resolveTagIdsForImport(
            List<ExternalTagItem> externalTags,
            String studio,
            String platform,
            boolean autoCreateTags) {
        if (externalTags == null || externalTags.isEmpty()) {
            return List.of();
        }

        Map<String, Tag> allTagsByLower = loadAllTagsByLowerName(false);
        Set<Long> resolvedIds = new LinkedHashSet<>();
        List<ExternalTagItem> sorted = sortByVotesDesc(externalTags);

        for (ExternalTagItem ext : sorted) {
            String lower = ext.name().strip().toLowerCase(Locale.ROOT);
            Tag local = allTagsByLower.get(lower);
            if (local != null && local.getStatus() == TagStatus.ENABLED) {
                resolvedIds.add(local.getId());
                if (resolvedIds.size() >= MAX_ANIME_TAGS) {
                    return List.copyOf(resolvedIds);
                }
            }
        }

        if (!autoCreateTags) {
            return List.copyOf(resolvedIds);
        }

        int maxToCreate = Math.min(syncProperties.maxAutoCreateTags(), MAX_ANIME_TAGS - resolvedIds.size());
        List<String> namesToCreate = new ArrayList<>();
        Set<String> candidateLowers = new LinkedHashSet<>();
        for (ExternalTagItem ext : sorted) {
            if (namesToCreate.size() >= maxToCreate) {
                break;
            }
            String name = ext.name().strip();
            String lower = name.toLowerCase(Locale.ROOT);
            if (allTagsByLower.containsKey(lower)
                    || !candidateLowers.add(lower)
                    || isNoiseTag(name, studio, platform)) {
                continue;
            }
            namesToCreate.add(name);
        }

        if (!namesToCreate.isEmpty()) {
            try {
                tagService.batchCreateTags(new BatchCreateTagsRequest(namesToCreate));
            } catch (BusinessException ex) {
                if (!AnimeApiCode.TAG_NAME_ALREADY_EXISTS.code().equals(ex.getApiCode().code())) {
                    throw ex;
                }
                log.debug("并发批量创建标签命中唯一约束，继续回查已有启用标签");
            }
            Map<String, Tag> refreshedEnabled = loadAllTagsByLowerName(true);
            for (String lower : candidateLowers) {
                Tag created = refreshedEnabled.get(lower);
                if (created != null) {
                    resolvedIds.add(created.getId());
                    if (resolvedIds.size() >= MAX_ANIME_TAGS) {
                        break;
                    }
                }
            }
        }

        return List.copyOf(resolvedIds);
    }

    static boolean isNoiseTag(String tagName, String studio, String platform) {
        if (!StringUtils.hasText(tagName)) {
            return true;
        }
        String trimmed = tagName.strip();
        if (trimmed.length() < 2 || trimmed.length() > 32) {
            return true;
        }
        if (PURE_YEAR_OR_MONTH_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (NOISE_TAGS.contains(lower)) {
            return true;
        }
        if (StringUtils.hasText(platform) && lower.equals(platform.strip().toLowerCase(Locale.ROOT))) {
            return true;
        }
        return StringUtils.hasText(studio) && lower.equals(studio.strip().toLowerCase(Locale.ROOT));
    }

    private Map<String, Tag> loadAllTagsByLowerName(boolean enabledOnly) {
        LambdaQueryWrapper<Tag> query = new LambdaQueryWrapper<Tag>()
                .select(Tag::getId, Tag::getName, Tag::getStatus);
        if (enabledOnly) {
            query.eq(Tag::getStatus, TagStatus.ENABLED);
        }
        List<Tag> tags = tagMapper.selectList(query);
        Map<String, Tag> byLower = new HashMap<>(tags.size());
        for (Tag tag : tags) {
            if (StringUtils.hasText(tag.getName())) {
                byLower.put(tag.getName().strip().toLowerCase(Locale.ROOT), tag);
            }
        }
        return byLower;
    }

    private List<ExternalTagItem> sortByVotesDesc(List<ExternalTagItem> externalTags) {
        return externalTags.stream()
                .filter(tag -> tag != null && StringUtils.hasText(tag.name()))
                .sorted(Comparator.comparingInt(ExternalTagItem::count).reversed())
                .toList();
    }
}
