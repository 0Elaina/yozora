package com.nep.yozora.interaction.watch.service.impl;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.watch.mapper.WatchHistoryMapper;
import com.nep.yozora.interaction.watch.model.entity.WatchHistory;
import com.nep.yozora.interaction.watch.model.vo.WatchHistoryItemVO;
import com.nep.yozora.interaction.watch.service.WatchHistoryService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WatchHistoryServiceImpl implements WatchHistoryService {
    private final WatchHistoryMapper watchHistoryMapper;
    private final AnimeInternalClient animeInternalClient;
    private final EpisodeInternalClient episodeInternalClient;

    /**
     * 分页查询指定用户的观看历史列表
     *
     * @param userId 用户 ID
     * @param query  分页查询参数
     * @return 观看历史卡片分页结果
     */
    @Override
    public PageResult<WatchHistoryItemVO> pageHistories(Long userId, PageQuery query) {
        // 按最近观看时间与番剧 ID 倒序分页查询用户观看历史
        IPage<WatchHistory> page = watchHistoryMapper.selectPage(
                PageUtils.toPage(query), new LambdaQueryWrapper<WatchHistory>()
                        .eq(WatchHistory::getUserId, userId)
                        .orderByDesc(WatchHistory::getWatchedAt)
                        .orderByDesc(WatchHistory::getAnimeId));
        List<WatchHistory> records = page.getRecords();

        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 批量拉取关联番剧与分集的内部摘要并构建映射
        List<Long> animeIds = records.stream().map(WatchHistory::getAnimeId).distinct().toList();
        List<Long> episodeIds = records.stream().map(WatchHistory::getEpisodeId).distinct().toList();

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

        // 组装观看历史卡片分页结果
        return PageUtils.of(page, history -> WatchHistoryItemVO.of(history,
                animeMap.get(history.getAnimeId()),
                episodeMap.get(history.getEpisodeId())));
    }

    /**
     * 批量删除指定用户的观看历史记录
     *
     * @param userId   用户 ID
     * @param animeIds 番剧 ID 列表
     */
    @Override
    public void deleteHistories(Long userId, List<Long> animeIds) {
        if (animeIds == null || animeIds.isEmpty()) {
            return;
        }

        // 去重后按用户 ID 与番剧 ID 集合批量删除观看历史
        List<Long> distinctIds = animeIds.stream().distinct().toList();

        watchHistoryMapper.delete(new LambdaQueryWrapper<WatchHistory>()
                .eq(WatchHistory::getUserId, userId)
                .in(WatchHistory::getAnimeId, distinctIds));
    }

    /**
     * 清空指定用户的全部观看历史记录
     *
     * @param userId 用户 ID
     */
    @Override
    public void clearHistories(Long userId) {
        // 删除该用户下的全部观看历史记录
        watchHistoryMapper.delete(new LambdaQueryWrapper<WatchHistory>().eq(WatchHistory::getUserId, userId));
    }
}
