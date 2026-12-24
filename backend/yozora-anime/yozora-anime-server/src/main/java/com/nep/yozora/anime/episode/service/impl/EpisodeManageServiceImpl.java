package com.nep.yozora.anime.episode.service.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.common.mq.AnimeEventPublisher;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.model.EpisodeNumberKey;
import com.nep.yozora.anime.episode.model.dto.BatchCreateEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.ReorderEpisodesRequest;
import com.nep.yozora.anime.episode.model.dto.SaveEpisodeRequest;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.anime.episode.model.vo.BatchCreateEpisodesVO;
import com.nep.yozora.anime.episode.model.vo.SkippedEpisodeVO;
import com.nep.yozora.anime.episode.service.EpisodeManageService;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.episode.utils.EpisodeUtils;
import com.nep.yozora.common.core.context.AuthContext;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeManageServiceImpl implements EpisodeManageService {
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final TransactionTemplate transactionTemplate;
    private final AnimeEventPublisher animeEventPublisher;

    /**
     * 为指定番剧创建草稿剧集
     *
     * @param animeId 番剧ID
     * @param request 保存剧集请求参数
     * @return 新建剧集的ID字符串
     */
    @Override
    public String createEpisode(Long animeId, SaveEpisodeRequest request) {
        // 校验所属番剧是否存在且未删除
        requireActiveAnime(animeId);

        // 规范化集数编号并确定排序值，未指定时自动顺延
        String episodeNumber = request.episodeNumber().strip();
        int sortOrder = request.sortOrder() != null
                ? request.sortOrder()
                : EpisodeUtils.nextSortOrder(
                        episodeMapper.selectMaxSortOrderByAnimeId(animeId));

        // 构建草稿状态的剧集实体
        Episode episode = buildDraftEpisode(
                animeId,
                request,
                episodeNumber,
                sortOrder);

        // 持久化剧集记录，集数唯一索引冲突时转为业务异常
        try {
            episodeMapper.insert(episode);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EPISODE_NUMBER_ALREADY_EXISTS);
        }

        log.info("管理端新增分集成功: operatorId={}, animeId={}, episodeId={}, episodeType={}, episodeNumber={}",
                AuthContext.currentAccountId(), animeId, episode.getId(), episode.getEpisodeType(), episodeNumber);
        return String.valueOf(episode.getId());
    }

    /**
     * 为指定番剧批量创建草稿剧集
     *
     * @param animeId 番剧ID
     * @param request 批量创建剧集请求参数
     * @return 批量创建结果视图对象，包含成功数量与跳过项列表
     */
    @Override
    public BatchCreateEpisodesVO batchCreateEpisodes(Long animeId, BatchCreateEpisodesRequest request) {
        // 校验所属番剧是否存在且未删除
        requireActiveAnime(animeId);

        // 对请求内的剧集按类型与集数去重，重复项记入跳过列表
        Map<EpisodeNumberKey, SaveEpisodeRequest> uniqueByKey = new LinkedHashMap<>();
        List<SkippedEpisodeVO> skippedItems = new ArrayList<>();

        for (SaveEpisodeRequest item : request.items()) {
            String trimmedNumber = item.episodeNumber().strip();
            EpisodeNumberKey key = new EpisodeNumberKey(
                    item.episodeType(),
                    trimmedNumber.toLowerCase(Locale.ROOT));

            if (uniqueByKey.putIfAbsent(key, item) != null) {
                skippedItems.add(new SkippedEpisodeVO(item.episodeType(), trimmedNumber));
            }
        }

        // 查询数据库中已存在的剧集键并筛选待创建项
        Set<EpisodeNumberKey> existingKeys = new HashSet<>(
                episodeMapper.selectExistingNumberKeys(animeId, uniqueByKey.keySet()));
        List<SaveEpisodeRequest> pendingItems = new ArrayList<>();

        for (Map.Entry<EpisodeNumberKey, SaveEpisodeRequest> entry : uniqueByKey.entrySet()) {
            if (existingKeys.contains(entry.getKey())) {
                skippedItems.add(
                        new SkippedEpisodeVO(entry.getValue().episodeType(), entry.getValue().episodeNumber().strip()));
                continue;
            }
            pendingItems.add(entry.getValue());
        }

        int createdCount = 0;
        if (!pendingItems.isEmpty()) {
            // 按需查询当前最大排序值并为待创建剧集分配排序
            boolean needsAutoSort = pendingItems.stream().anyMatch(item -> item.sortOrder() == null);
            int runningMaxSort = needsAutoSort ? episodeMapper.selectMaxSortOrderByAnimeId(animeId) : 0;

            List<Episode> toInsert = new ArrayList<>(pendingItems.size());
            for (SaveEpisodeRequest item : pendingItems) {
                int sortOrder;
                if (item.sortOrder() != null) {
                    sortOrder = item.sortOrder();
                    runningMaxSort = Math.max(runningMaxSort, sortOrder);
                } else {
                    runningMaxSort = EpisodeUtils.nextSortOrder(runningMaxSort);
                    sortOrder = runningMaxSort;
                }
                toInsert.add(buildDraftEpisode(animeId, item, item.episodeNumber().strip(), sortOrder));
            }

            // 在事务内批量入库，集数唯一索引冲突时转为业务异常
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    episodeMapper.insert(toInsert);
                });
            } catch (DuplicateKeyException ex) {
                throw new BusinessException(AnimeApiCode.EPISODE_NUMBER_ALREADY_EXISTS);
            }
            createdCount = toInsert.size();
        }

        log.info("管理端批量新增分集完成: operatorId={}, animeId={}, requestedCount={}, createdCount={}, skippedCount={}",
                AuthContext.currentAccountId(), animeId, request.items().size(), createdCount, skippedItems.size());
        return new BatchCreateEpisodesVO(createdCount, skippedItems);
    }

    /**
     * 更新指定剧集的基本信息
     *
     * @param episodeId 剧集ID
     * @param request   保存剧集请求参数
     */
    @Override
    public void updateEpisode(Long episodeId, SaveEpisodeRequest request) {
        // 查询未删除的剧集记录并校验所属番剧状态
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }
        requireActiveAnime(episode.getAnimeId());

        // 规范化文本字段并确定排序值，未传排序值时沿用原值
        String episodeNumber = request.episodeNumber().strip();
        String title = StrUtils.stripToNull(request.title());
        String originalTitle = StrUtils.stripToNull(request.originalTitle());
        String summary = StrUtils.stripToNull(request.summary());
        int sortOrder = request.sortOrder() != null ? request.sortOrder() : episode.getSortOrder();

        boolean mainCountChanged = episode.getPublishStatus() == EpisodePublishStatus.PUBLISHED
                && (episode.getEpisodeType() == EpisodeType.MAIN) != (request.episodeType() == EpisodeType.MAIN);

        // 在事务内更新分集信息并在已上架正片数量变化时写入番剧变更 Outbox 事件
        try {
            transactionTemplate.executeWithoutResult(status -> {
                episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                        .eq(Episode::getId, episodeId)
                        .isNull(Episode::getDeletedAt)
                        .set(Episode::getEpisodeType, request.episodeType())
                        .set(Episode::getEpisodeNumber, episodeNumber)
                        .set(Episode::getTitle, title)
                        .set(Episode::getOriginalTitle, originalTitle)
                        .set(Episode::getSummary, summary)
                        .set(Episode::getAirDate, request.airDate())
                        .set(Episode::getSortOrder, sortOrder)
                        .set(Episode::getUpdatedAt, TimeUtils.utcNow()));
                if (mainCountChanged) {
                    animeEventPublisher.publishAnimeChanged(List.of(episode.getAnimeId()));
                }
            });
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EPISODE_NUMBER_ALREADY_EXISTS);
        }

        // 事务提交后清理已发布剧集的对应缓存
        if (episode.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
            episodeCacheHelper.evictByAnime(episode.getAnimeId(), List.of(episodeId), mainCountChanged);
        }
        log.info("管理端编辑分集成功: operatorId={}, animeId={}, episodeId={}, episodeType={}, episodeNumber={}",
                AuthContext.currentAccountId(), episode.getAnimeId(), episodeId, request.episodeType(), episodeNumber);
    }

    /**
     * 批量调整指定番剧下剧集的排序值
     *
     * @param animeId 番剧ID
     * @param request 剧集排序请求参数
     */
    @Override
    public void reorderEpisodes(Long animeId, ReorderEpisodesRequest request) {
        // 校验所属番剧是否存在且未删除
        requireActiveAnime(animeId);

        // 校验排序列表中是否存在重复的分集 ID
        Set<Long> seenIds = new HashSet<>();
        if (request.items().stream().anyMatch(item -> !seenIds.add(item.episodeId()))) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "排序列表中存在重复的分集 ID");
        }

        // 查询目标剧集并校验是否全部归属该番剧且未删除
        List<Episode> targets = episodeMapper.selectList(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getPublishStatus)
                .eq(Episode::getAnimeId, animeId)
                .in(Episode::getId, seenIds)
                .isNull(Episode::getDeletedAt));

        if (targets.size() != seenIds.size()) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 在事务内批量更新剧集排序值
        transactionTemplate.executeWithoutResult(status -> {
            episodeMapper.batchUpdateSortOrders(animeId, request.items(), TimeUtils.utcNow());
        });

        // 若受影响剧集中包含已发布项则清理对应缓存
        List<Long> publishedIds = targets.stream()
                .filter(ep -> ep.getPublishStatus() == EpisodePublishStatus.PUBLISHED)
                .map(Episode::getId)
                .toList();
        if (!publishedIds.isEmpty()) {
            episodeCacheHelper.evictByAnime(animeId, publishedIds, false);
        }
        log.info("管理端批量调整分集排序完成: operatorId={}, animeId={}, updatedCount={}",
                AuthContext.currentAccountId(), animeId, request.items().size());
    }

    private void requireActiveAnime(Long animeId) {
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
    }

    private Episode buildDraftEpisode(Long animeId, SaveEpisodeRequest request, String episodeNumber, int sortOrder) {
        Episode episode = new Episode();
        episode.setAnimeId(animeId);
        episode.setEpisodeType(request.episodeType());
        episode.setEpisodeNumber(episodeNumber);
        episode.setTitle(StrUtils.stripToNull(request.title()));
        episode.setOriginalTitle(StrUtils.stripToNull(request.originalTitle()));
        episode.setSummary(StrUtils.stripToNull(request.summary()));
        episode.setAirDate(request.airDate());
        episode.setSortOrder(sortOrder);
        episode.setPublishStatus(EpisodePublishStatus.DRAFT);
        return episode;
    }

}
