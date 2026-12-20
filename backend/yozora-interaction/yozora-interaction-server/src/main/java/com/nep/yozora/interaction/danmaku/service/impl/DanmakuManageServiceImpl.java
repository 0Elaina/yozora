package com.nep.yozora.interaction.danmaku.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.danmaku.mapper.DanmakuMapper;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuAnimeDelta;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuPageQuery;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuManageItemVO;
import com.nep.yozora.interaction.danmaku.service.DanmakuManageService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DanmakuManageServiceImpl implements DanmakuManageService {

    private final DanmakuMapper danmakuMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final AnimeInternalClient animeInternalClient;
    private final EpisodeInternalClient episodeInternalClient;
    private final UserInternalClient userInternalClient;

    /**
     * 多维度分页检索未逻辑删除的弹幕列表
     *
     * @param query 检索与分页参数
     * @return 弹幕治理分页结果
     */
    @Override
    public PageResult<DanmakuManageItemVO> pageDanmakus(DanmakuPageQuery query) {
        if (query.getStatus() != null && !query.getStatus().isModerable()) {
            throw new BusinessException(ApiCode.VALIDATION_FAILED, "状态筛选仅支持 NORMAL 或 HIDDEN");
        }
        if (query.getCreatedFrom() != null
                && query.getCreatedTo() != null
                && query.getCreatedFrom().isAfter(query.getCreatedTo())) {
            throw new BusinessException(ApiCode.VALIDATION_FAILED, "开始时间不能晚于结束时间");
        }

        // 固定排除已逻辑删除记录，叠加多维度筛选条件并按创建时间倒序分页
        LambdaQueryWrapper<Danmaku> wrapper = new LambdaQueryWrapper<Danmaku>()
                .ne(Danmaku::getStatus, DanmakuStatus.DELETED)
                .eq(query.getAnimeId() != null, Danmaku::getAnimeId, query.getAnimeId())
                .eq(query.getEpisodeId() != null, Danmaku::getEpisodeId, query.getEpisodeId())
                .eq(query.getUserId() != null, Danmaku::getUserId, query.getUserId())
                .eq(query.getStatus() != null, Danmaku::getStatus, query.getStatus())
                .ge(query.getCreatedFrom() != null, Danmaku::getCreatedAt, query.getCreatedFrom())
                .le(query.getCreatedTo() != null, Danmaku::getCreatedAt, query.getCreatedTo())
                .orderByDesc(Danmaku::getCreatedAt)
                .orderByDesc(Danmaku::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.apply(SqlUtils.likeSql("content"), SqlUtils.toContainsLikePattern(query.getKeyword()));
        }

        IPage<Danmaku> page = danmakuMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<Danmaku> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 批量拉取关联番剧、分集与发送者摘要并构建映射
        List<Long> animeIds = records.stream().map(Danmaku::getAnimeId).distinct().toList();
        List<Long> episodeIds = records.stream().map(Danmaku::getEpisodeId).distinct().toList();
        List<Long> userIds = records.stream().map(Danmaku::getUserId).distinct().toList();

        Map<Long, AnimeInternalSummaryDTO> animeMap = ResponseUtils.getListData(
                        animeInternalClient.batchGetAnimes(new AnimeBatchQueryRequest(animeIds)))
                .stream()
                .collect(Collectors.toMap(AnimeInternalSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));
        Map<Long, EpisodeInternalSummaryDTO> episodeMap = ResponseUtils.getListData(
                        episodeInternalClient.batchGetEpisodes(new EpisodeBatchQueryRequest(episodeIds)))
                .stream()
                .collect(Collectors.toMap(EpisodeInternalSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));
        Map<Long, UserSummaryDTO> userMap = ResponseUtils.getListData(
                        userInternalClient.batchGetUsers(new UserBatchQueryRequest(userIds)))
                .stream()
                .collect(Collectors.toMap(UserSummaryDTO::id, Function.identity(),
                        (existing, replacement) -> existing));

        return PageUtils.of(page, item -> DanmakuManageItemVO.of(
                item,
                animeMap.get(item.getAnimeId()),
                episodeMap.get(item.getEpisodeId()),
                userMap.get(item.getUserId())));
    }

    /**
     * 更新单条未逻辑删除弹幕的治理状态（NORMAL / HIDDEN）
     *
     * @param danmakuId    弹幕 ID
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long danmakuId, DanmakuStatus targetStatus) {
        if (targetStatus == null || !targetStatus.isModerable()) {
            throw new BusinessException(ApiCode.VALIDATION_FAILED, "目标状态仅支持 NORMAL 或 HIDDEN");
        }

        // 先校验单条记录存在且未逻辑删除，同状态时幂等返回
        Danmaku existing = danmakuMapper.selectById(danmakuId);
        if (existing == null || existing.getStatus() == DanmakuStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.DANMAKU_NOT_FOUND);
        }
        if (existing.getStatus() == targetStatus) {
            return;
        }

        OffsetDateTime now = TimeUtils.utcNow();
        List<DanmakuAnimeDelta> deltas = danmakuMapper.updateStatusReturningDeltas(
                List.of(danmakuId), targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 批量更新未逻辑删除弹幕的治理状态（NORMAL / HIDDEN）
     *
     * @param danmakuIds   弹幕 ID 列表
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateStatus(List<Long> danmakuIds, DanmakuStatus targetStatus) {
        if (targetStatus == null || !targetStatus.isModerable()) {
            throw new BusinessException(ApiCode.VALIDATION_FAILED, "目标状态仅支持 NORMAL 或 HIDDEN");
        }
        if (danmakuIds == null || danmakuIds.isEmpty()) {
            return;
        }

        // 去重后按主键升序加锁更新，跳过不存在、已逻辑删除或已同状态记录
        List<Long> distinctIds = danmakuIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();
        List<DanmakuAnimeDelta> deltas = danmakuMapper.updateStatusReturningDeltas(distinctIds, targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 逻辑删除单条未删除弹幕
     *
     * @param danmakuId 弹幕 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDanmaku(Long danmakuId) {
        OffsetDateTime now = TimeUtils.utcNow();
        List<DanmakuAnimeDelta> deltas = danmakuMapper.softDeleteReturningDeltas(List.of(danmakuId), now);
        if (deltas.isEmpty()) {
            throw new BusinessException(InteractionApiCode.DANMAKU_NOT_FOUND);
        }
        syncStatsForDeletion(deltas, now);
    }

    /**
     * 批量逻辑删除未删除弹幕
     *
     * @param danmakuIds 弹幕 ID 列表
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDeleteDanmakus(List<Long> danmakuIds) {
        if (danmakuIds == null || danmakuIds.isEmpty()) {
            return;
        }

        List<Long> distinctIds = danmakuIds.stream().distinct().toList();
        OffsetDateTime now = TimeUtils.utcNow();
        List<DanmakuAnimeDelta> deltas = danmakuMapper.softDeleteReturningDeltas(distinctIds, now);
        syncStatsForDeletion(deltas, now);
    }

    private void syncStatsForStatusChange(
            List<DanmakuAnimeDelta> deltas, DanmakuStatus targetStatus, OffsetDateTime now) {
        List<AnimeCountDelta> countDeltas = deltas.stream()
                .filter(delta -> delta.getAffectedCount() != null && delta.getAffectedCount() > 0)
                .map(delta -> new AnimeCountDelta(delta.getAnimeId(), delta.getAffectedCount()))
                .toList();
        if (countDeltas.isEmpty()) {
            return;
        }
        if (targetStatus == DanmakuStatus.NORMAL) {
            animeStatsMapper.batchIncrementDanmakuCount(countDeltas, now);
        } else {
            animeStatsMapper.batchDecrementDanmakuCount(countDeltas, now);
        }
    }

    private void syncStatsForDeletion(List<DanmakuAnimeDelta> deltas, OffsetDateTime now) {
        List<AnimeCountDelta> countDeltas = deltas.stream()
                .filter(delta -> delta.getNormalCount() != null && delta.getNormalCount() > 0)
                .map(delta -> new AnimeCountDelta(delta.getAnimeId(), delta.getNormalCount()))
                .toList();
        if (!countDeltas.isEmpty()) {
            animeStatsMapper.batchDecrementDanmakuCount(countDeltas, now);
        }
    }
}
