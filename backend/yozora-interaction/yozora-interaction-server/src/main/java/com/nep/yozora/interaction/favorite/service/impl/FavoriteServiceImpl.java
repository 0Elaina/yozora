package com.nep.yozora.interaction.favorite.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.favorite.mapper.UserFavoriteMapper;
import com.nep.yozora.interaction.favorite.model.entity.UserFavorite;
import com.nep.yozora.interaction.favorite.model.vo.FavoriteItemVO;
import com.nep.yozora.interaction.favorite.service.FavoriteService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class FavoriteServiceImpl implements FavoriteService {
    private final UserFavoriteMapper favoriteMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final AnimeInternalClient animeInternalClient;
    private final TransactionTemplate transactionTemplate;
    private final InteractionEventPublisher interactionEventPublisher;

    /**
     * 幂等收藏指定番剧
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     */
    @Override
    public void addFavorite(Long userId, Long animeId) {
        // 事务外校验目标番剧存在且处于已上架状态
        ApiResponse<AnimeInternalSummaryDTO> response = animeInternalClient.getAnime(animeId);
        AnimeInternalSummaryDTO animeSummary = response != null ? response.data() : null;
        if (animeSummary == null || !animeSummary.available()) {
            throw new BusinessException(InteractionApiCode.FAVORITE_ANIME_UNAVAILABLE);
        }

        // 本地短事务内幂等写入收藏记录并按实际写入行数原子递增收藏计数
        OffsetDateTime now = TimeUtils.utcNow();
        transactionTemplate.executeWithoutResult(status -> {
            int inserted = favoriteMapper.insertIgnore(userId, animeId, now);
            if (inserted > 0) {
                animeStatsMapper.incrementFavoriteCount(animeId, now);
                interactionEventPublisher.publishAnimeStatsChangedQuietly(animeId);
            }
        });
    }

    /**
     * 幂等取消收藏指定番剧
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeFavorite(Long userId, Long animeId) {
        // 不校验番剧当前状态，确保已下架或已删除番剧仍可随时取消收藏
        int deleted = favoriteMapper.delete(new LambdaQueryWrapper<UserFavorite>()
                .eq(UserFavorite::getUserId, userId)
                .eq(UserFavorite::getAnimeId, animeId));
        if (deleted > 0) {
            animeStatsMapper.decrementFavoriteCount(animeId, TimeUtils.utcNow());
            interactionEventPublisher.publishAnimeStatsChangedQuietly(animeId);
        }
    }

    /**
     * 分页查询指定用户的收藏列表
     *
     * @param userId 用户 ID
     * @param query  分页查询参数
     * @return 收藏番剧卡片分页结果
     */
    @Override
    public PageResult<FavoriteItemVO> pageFavorites(Long userId, PageQuery query) {
        // 按收藏时间倒序分页查询收藏记录
        IPage<UserFavorite> page = favoriteMapper.selectPage(
                PageUtils.toPage(query),
                new LambdaQueryWrapper<UserFavorite>()
                        .eq(UserFavorite::getUserId, userId)
                        .orderByDesc(UserFavorite::getCreatedAt)
                        .orderByDesc(UserFavorite::getAnimeId));

        List<UserFavorite> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 批量查询番剧内部摘要并按番剧 ID 建索引回填视图
        List<Long> animeIds = records.stream().map(UserFavorite::getAnimeId).distinct().toList();
        ApiResponse<List<AnimeInternalSummaryDTO>> response = animeInternalClient.batchGetAnimes(
                new AnimeBatchQueryRequest(animeIds));
        List<AnimeInternalSummaryDTO> summaries = response != null && response.data() != null
                ? response.data()
                : List.of();
        Map<Long, AnimeInternalSummaryDTO> summaryMap = summaries.stream()
                .collect(Collectors.toMap(
                        AnimeInternalSummaryDTO::id,
                        Function.identity(),
                        (existing, replacement) -> existing));

        return PageUtils.of(page, favorite -> FavoriteItemVO.of(favorite, summaryMap.get(favorite.getAnimeId())));
    }
}
