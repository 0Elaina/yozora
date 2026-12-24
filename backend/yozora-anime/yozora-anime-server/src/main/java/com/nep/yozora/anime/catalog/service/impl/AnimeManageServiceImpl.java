package com.nep.yozora.anime.catalog.service.impl;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.constants.CatalogRedisConstants;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.mapper.AnimeTagMapper;
import com.nep.yozora.anime.catalog.model.dto.BatchDeleteAnimesRequest;
import com.nep.yozora.anime.catalog.model.dto.SaveAnimeRequest;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.entity.AnimeTag;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.catalog.service.AnimeManageService;
import com.nep.yozora.anime.category.mapper.CategoryMapper;
import com.nep.yozora.anime.category.model.entity.Category;
import com.nep.yozora.anime.common.event.AnimesDeletedEvent;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.service.EpisodeLifecycleService;
import com.nep.yozora.anime.tag.mapper.TagMapper;
import com.nep.yozora.anime.tag.model.entity.Tag;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.file.api.helper.FileAssetHelper;
import com.nep.yozora.file.api.helper.FileCleanupOutboxHelper;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AnimeManageServiceImpl implements AnimeManageService {
    private final AnimeMapper animeMapper;
    private final AnimeTagMapper animeTagMapper;
    private final CategoryMapper categoryMapper;
    private final TagMapper tagMapper;
    private final FileAssetHelper fileAssetHelper;
    private final FileCleanupOutboxHelper fileCleanupOutboxHelper;
    private final RedisHelper redisHelper;
    private final TransactionTemplate transactionTemplate;
    private final EpisodeLifecycleService episodeLifecycleService;
    private final AnimeEventPublisher animeEventPublisher;
    private final ApplicationEventPublisher applicationEventPublisher;

    /**
     * 新增番剧
     *
     * @param request 番剧保存请求
     * @return 新增番剧ID
     */
    @Override
    public String createAnime(SaveAnimeRequest request) {
        // 校验分类与标签
        if (!categoryMapper.exists(new LambdaQueryWrapper<Category>()
                .eq(Category::getId, request.categoryId()))) {
            throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
        }
        List<Long> tagIds = validateTagIds(request.tagIds());

        // 批量原子校验并认领封面与横幅图片资源
        List<FileClaimItem> claimItems = new ArrayList<>(2);
        if (request.coverFileId() != null) {
            claimItems.add(FileClaimItem.publicAsset(request.coverFileId(), FileCategory.IMAGE));
        }
        if (request.bannerFileId() != null) {
            claimItems.add(FileClaimItem.publicAsset(request.bannerFileId(), FileCategory.IMAGE));
        }
        Map<Long, FileObjectDTO> claimedFiles = fileAssetHelper.claimAssets(
                claimItems, AnimeApiCode.ANIME_FILE_INVALID);
        FileObjectDTO coverFile = request.coverFileId() == null ? null : claimedFiles.get(request.coverFileId());
        FileObjectDTO bannerFile = request.bannerFileId() == null ? null : claimedFiles.get(request.bannerFileId());

        // 清洗别名并去重
        List<String> aliases = List.of();
        if (request.aliases() != null) {
            aliases = request.aliases().stream()
                    .map(String::strip)
                    .filter(StringUtils::hasText)
                    .distinct()
                    .toList();
        }

        // 确定首播年份，未显式传入时从首播日期提取
        Integer releaseYear = null;
        if (request.releaseYear() != null) {
            releaseYear = request.releaseYear();
        } else if (request.releaseDate() != null) {
            releaseYear = request.releaseDate().getYear();
        }

        // 组装番剧实体，默认草稿状态
        Anime anime = new Anime();
        anime.setTitle(request.title().strip());
        anime.setOriginalTitle(StringUtils.hasText(request.originalTitle()) ? request.originalTitle().strip() : null);
        anime.setAliases(aliases);
        anime.setSummary(StringUtils.hasText(request.summary()) ? request.summary().strip() : null);
        anime.setCategoryId(request.categoryId());
        anime.setCoverFileId(coverFile == null ? null : coverFile.id());
        anime.setCoverObjectKey(coverFile == null ? null : coverFile.objectKey());
        anime.setBannerFileId(bannerFile == null ? null : bannerFile.id());
        anime.setBannerObjectKey(bannerFile == null ? null : bannerFile.objectKey());
        anime.setStudio(StringUtils.hasText(request.studio()) ? request.studio().strip() : null);
        anime.setRegion(request.region());
        anime.setReleaseDate(request.releaseDate());
        anime.setReleaseYear(releaseYear);
        anime.setReleaseSeason(request.releaseSeason());
        anime.setBroadcastWeekday(request.broadcastWeekday());
        anime.setTotalEpisodes(request.totalEpisodes());
        anime.setBroadcastStatus(request.broadcastStatus());
        anime.setPublishStatus(PublishStatus.DRAFT);

        // 事务内保存番剧及标签关联；仅在事务明确回滚时补偿清理本次已独占认领的图片
        return fileCleanupOutboxHelper.executeWithRollbackCompensation(
                transactionTemplate,
                claimedFiles.keySet(),
                "createAnime:title=" + anime.getTitle(),
                () -> {
                    animeMapper.insert(anime);
                    if (!tagIds.isEmpty()) {
                        List<AnimeTag> animeTags = tagIds.stream()
                                .map(tagId -> {
                                    AnimeTag animeTag = new AnimeTag();
                                    animeTag.setAnimeId(anime.getId());
                                    animeTag.setTagId(tagId);
                                    return animeTag;
                                })
                                .toList();
                        animeTagMapper.insert(animeTags);
                    }

                    log.info("管理端新增番剧成功: operatorId={}, animeId={}, title={}", AuthContext.currentAccountId(),
                            anime.getId(), anime.getTitle());
                    return String.valueOf(anime.getId());
                });
    }

    /**
     * 更新番剧信息及关联标签
     *
     * @param animeId 番剧 ID
     * @param request 番剧保存请求参数
     */
    @Override
    public void updateAnime(Long animeId, SaveAnimeRequest request) {
        // 校验番剧、分类及标签有效性
        Anime existing = requireActiveAnime(animeId);
        if (!categoryMapper.exists(new LambdaQueryWrapper<Category>()
                .eq(Category::getId, request.categoryId()))) {
            throw new BusinessException(AnimeApiCode.CATEGORY_NOT_FOUND);
        }
        List<Long> tagIds = validateTagIds(request.tagIds());

        // 已上架番剧禁止清空封面（先于文件认领校验，避免误认领横幅图）
        if (request.coverFileId() == null && existing.getPublishStatus() == PublishStatus.PUBLISHED) {
            throw new BusinessException(AnimeApiCode.ANIME_COVER_REQUIRED);
        }

        // 批量原子校验并认领发生变更的封面与横幅图片资源
        boolean coverChanged = request.coverFileId() != null
                && !request.coverFileId().equals(existing.getCoverFileId());
        boolean bannerChanged = request.bannerFileId() != null
                && !request.bannerFileId().equals(existing.getBannerFileId());
        List<FileClaimItem> claimItems = new ArrayList<>(2);
        if (coverChanged) {
            claimItems.add(FileClaimItem.publicAsset(request.coverFileId(), FileCategory.IMAGE));
        }
        if (bannerChanged) {
            claimItems.add(FileClaimItem.publicAsset(request.bannerFileId(), FileCategory.IMAGE));
        }
        Map<Long, FileObjectDTO> claimedFiles = fileAssetHelper.claimAssets(
                claimItems, AnimeApiCode.ANIME_FILE_INVALID);

        Long newCoverFileId = null;
        String newCoverObjectKey = null;
        if (coverChanged) {
            FileObjectDTO coverFile = claimedFiles.get(request.coverFileId());
            newCoverFileId = coverFile.id();
            newCoverObjectKey = coverFile.objectKey();
        } else if (request.coverFileId() != null) {
            newCoverFileId = existing.getCoverFileId();
            newCoverObjectKey = existing.getCoverObjectKey();
        }

        Long newBannerFileId = null;
        String newBannerObjectKey = null;
        if (bannerChanged) {
            FileObjectDTO bannerFile = claimedFiles.get(request.bannerFileId());
            newBannerFileId = bannerFile.id();
            newBannerObjectKey = bannerFile.objectKey();
        } else if (request.bannerFileId() != null) {
            newBannerFileId = existing.getBannerFileId();
            newBannerObjectKey = existing.getBannerObjectKey();
        }

        // 清洗文本字段并推导上映年份
        String title = request.title().strip();
        String originalTitle = StringUtils.hasText(request.originalTitle()) ? request.originalTitle().strip() : null;
        List<String> aliases = request.aliases() == null
                ? List.of()
                : request.aliases().stream()
                        .map(String::strip)
                        .filter(StringUtils::hasText)
                        .distinct()
                        .toList();
        String summary = StringUtils.hasText(request.summary()) ? request.summary().strip() : null;
        String studio = StringUtils.hasText(request.studio()) ? request.studio().strip() : null;
        Integer releaseYear = null;
        if (request.releaseYear() != null) {
            releaseYear = request.releaseYear();
        } else if (request.releaseDate() != null) {
            releaseYear = request.releaseDate().getYear();
        }
        OffsetDateTime now = TimeUtils.utcNow();

        // 构建主表更新语句与标签关联列表
        LambdaUpdateWrapper<Anime> updateWrapper = new LambdaUpdateWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt)
                .set(Anime::getTitle, title)
                .set(Anime::getOriginalTitle, originalTitle)
                .set(Anime::getAliases, aliases, PgJsonbTypeHandler.MAPPING)
                .set(Anime::getSummary, summary)
                .set(Anime::getCategoryId, request.categoryId())
                .set(Anime::getCoverFileId, newCoverFileId)
                .set(Anime::getCoverObjectKey, newCoverObjectKey)
                .set(Anime::getBannerFileId, newBannerFileId)
                .set(Anime::getBannerObjectKey, newBannerObjectKey)
                .set(Anime::getStudio, studio)
                .set(Anime::getRegion, request.region())
                .set(Anime::getReleaseDate, request.releaseDate())
                .set(Anime::getReleaseYear, releaseYear)
                .set(Anime::getReleaseSeason, request.releaseSeason())
                .set(Anime::getBroadcastWeekday, request.broadcastWeekday())
                .set(Anime::getTotalEpisodes, request.totalEpisodes())
                .set(Anime::getBroadcastStatus, request.broadcastStatus())
                .set(Anime::getUpdatedAt, now);

        List<AnimeTag> animeTags = tagIds.stream()
                .map(tagId -> {
                    AnimeTag animeTag = new AnimeTag();
                    animeTag.setAnimeId(animeId);
                    animeTag.setTagId(tagId);
                    return animeTag;
                }).toList();

        final Long targetCoverFileId = newCoverFileId;
        final Long targetBannerFileId = newBannerFileId;

        // 在事务内行锁番剧记录，核验并发图片变更，更新主表/标签并同事务写入旧图清理与变更 Outbox 事件；仅在明确回滚时补偿新图
        Boolean isPublished = fileCleanupOutboxHelper.executeWithRollbackCompensation(
                transactionTemplate,
                claimedFiles.keySet(),
                "updateAnime:animeId=" + animeId,
                () -> {
                    Anime locked = animeMapper.selectActiveByIdForUpdate(animeId);
                    if (locked == null) {
                        throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
                    }
                    if (request.coverFileId() == null && locked.getPublishStatus() == PublishStatus.PUBLISHED) {
                        throw new BusinessException(AnimeApiCode.ANIME_COVER_REQUIRED);
                    }
                    if ((!coverChanged && !Objects.equals(request.coverFileId(), locked.getCoverFileId()))
                            || (!bannerChanged && !Objects.equals(request.bannerFileId(), locked.getBannerFileId()))) {
                        throw new BusinessException(ApiCode.CONFLICT, "番剧封面或头图已被其他操作修改，请刷新后重试");
                    }

                    animeMapper.update(null, updateWrapper);
                    animeTagMapper.delete(new LambdaQueryWrapper<AnimeTag>()
                            .eq(AnimeTag::getAnimeId, animeId));
                    if (!animeTags.isEmpty()) {
                        animeTagMapper.insert(animeTags);
                    }

                    Set<Long> obsoleteFileIds = new HashSet<>();
                    if (locked.getCoverFileId() != null
                            && !Objects.equals(locked.getCoverFileId(), targetCoverFileId)
                            && !Objects.equals(locked.getCoverFileId(), targetBannerFileId)) {
                        obsoleteFileIds.add(locked.getCoverFileId());
                    }
                    if (locked.getBannerFileId() != null
                            && !Objects.equals(locked.getBannerFileId(), targetBannerFileId)
                            && !Objects.equals(locked.getBannerFileId(), targetCoverFileId)) {
                        obsoleteFileIds.add(locked.getBannerFileId());
                    }
                    fileCleanupOutboxHelper.publishFileIdsInTransaction(obsoleteFileIds);

                    boolean activePublished = locked.getPublishStatus() == PublishStatus.PUBLISHED;
                    if (activePublished) {
                        animeEventPublisher.publishAnimeChanged(List.of(animeId));
                    }
                    return activePublished;
                });
        boolean published = Boolean.TRUE.equals(isPublished);

        // 事务提交后刷新已发布番剧的公开缓存（放送日历与详情）
        if (published) {
            redisHelper.delete(CatalogRedisConstants.publicKeys(animeId));
        }
        log.info("管理端编辑番剧成功: operatorId={}, animeId={}, title={}", AuthContext.currentAccountId(), animeId, title);
    }

    /**
     * 逻辑删除未发布的番剧及关联标签
     *
     * @param animeId 番剧 ID
     */
    @Override
    public void deleteAnime(Long animeId) {
        deleteAnimesByIds(List.of(animeId), true);
    }

    /**
     * 批量逻辑删除未发布的番剧及关联标签
     *
     * @param request 批量删除番剧请求参数
     */
    @Override
    public void batchDeleteAnimes(BatchDeleteAnimesRequest request) {
        deleteAnimesByIds(request.animeIds(), false);
    }

    /**
     * 按 ID 集合行锁逻辑删除未发布的番剧、级联删除关联剧集、清理标签关联并同事务写入图片清理 Outbox
     *
     * @param animeIds      待删除的番剧 ID 列表
     * @param requireExists 是否要求目标番剧必须存在，单条删除为 true，批量删除幂等跳过为 false
     */
    private void deleteAnimesByIds(List<Long> animeIds, boolean requireExists) {
        List<Long> distinctIds = animeIds.stream().distinct().sorted().toList();
        OffsetDateTime now = TimeUtils.utcNow();

        // 在事务内按主键升序行锁校验并逻辑删除番剧、清理标签关联、级联删除剧集并写入图片清理 Outbox
        List<Long> targetIds = new ArrayList<>();
        List<Long> deletedEpisodeIds = transactionTemplate.execute(status -> {
            targetIds.clear();
            List<Anime> targets = animeMapper.selectActiveByIdsForUpdate(distinctIds);
            if (targets.isEmpty()) {
                if (requireExists) {
                    throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
                }
                return List.of();
            }
            if (targets.stream().anyMatch(anime -> anime.getPublishStatus() == PublishStatus.PUBLISHED)) {
                throw new BusinessException(AnimeApiCode.ANIME_DELETE_FORBIDDEN);
            }

            List<Long> lockedIds = targets.stream().map(Anime::getId).toList();
            targetIds.addAll(lockedIds);

            animeMapper.update(null, new LambdaUpdateWrapper<Anime>()
                    .in(Anime::getId, lockedIds)
                    .isNull(Anime::getDeletedAt)
                    .set(Anime::getDeletedAt, now)
                    .set(Anime::getUpdatedAt, now));
            animeTagMapper.delete(new LambdaQueryWrapper<AnimeTag>()
                    .in(AnimeTag::getAnimeId, lockedIds));
            applicationEventPublisher.publishEvent(new AnimesDeletedEvent(lockedIds));
            List<Long> cascadedEpisodeIds = episodeLifecycleService.cascadeDeleteByAnimeIds(lockedIds, now);

            Set<Long> obsoleteFileIds = new HashSet<>();
            for (Anime anime : targets) {
                if (anime.getCoverFileId() != null) {
                    obsoleteFileIds.add(anime.getCoverFileId());
                }
                if (anime.getBannerFileId() != null) {
                    obsoleteFileIds.add(anime.getBannerFileId());
                }
            }
            fileCleanupOutboxHelper.publishFileIdsInTransaction(obsoleteFileIds);
            return cascadedEpisodeIds;
        });

        if (targetIds.isEmpty()) {
            return;
        }

        // 清理对应番剧及被删除剧集的关联缓存
        episodeLifecycleService.evictCachesForAnimes(targetIds, deletedEpisodeIds);
        log.info("管理端逻辑删除番剧完成: operatorId={}, requestedCount={}, deletedCount={}",
                AuthContext.currentAccountId(), distinctIds.size(), targetIds.size());
    }

    /**
     * 查询有效番剧记录
     *
     * @param animeId 番剧 ID
     * @return 未删除的番剧实体
     */
    private Anime requireActiveAnime(Long animeId) {
        Anime anime = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt));
        if (anime == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
        return anime;
    }

    /**
     * 去重并校验标签 ID 列表有效性
     *
     * @param rawTagIds 原始标签 ID 列表
     * @return 去重后的有效标签 ID 列表
     */
    private List<Long> validateTagIds(List<Long> rawTagIds) {
        if (rawTagIds == null || rawTagIds.isEmpty()) {
            return List.of();
        }
        // 去重并比对数据库中的标签数量
        List<Long> distinctIds = rawTagIds.stream().distinct().toList();
        long existingCount = tagMapper.selectCount(new LambdaQueryWrapper<Tag>()
                .in(Tag::getId, distinctIds));
        if (existingCount != distinctIds.size()) {
            throw new BusinessException(AnimeApiCode.TAG_NOT_FOUND);
        }
        return distinctIds;
    }
}
