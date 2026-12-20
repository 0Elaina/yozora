package com.nep.yozora.interaction.comment.support;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeBatchQueryRequest;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.utils.ResponseUtils;
import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserBatchQueryRequest;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

/**
 * 评论子域跨服务批量摘要回填辅助组件（按单次 100 条分片避免触发下游批量上限）
 */
@Component
@RequiredArgsConstructor
public class CommentSummarySupport {

    private final UserInternalClient userInternalClient;
    private final AnimeInternalClient animeInternalClient;
    private final EpisodeInternalClient episodeInternalClient;

    public Map<Long, UserSummaryDTO> batchGetUsers(Collection<Long> ids) {
        List<Long> distinctIds = distinctNonNull(ids);
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, UserSummaryDTO> result = new HashMap<>(distinctIds.size());
        for (int start = 0; start < distinctIds.size(); start += CommentConstants.BATCH_MAX_SIZE) {
            List<Long> batch = distinctIds.subList(
                    start, Math.min(start + CommentConstants.BATCH_MAX_SIZE, distinctIds.size()));
            for (UserSummaryDTO item : ResponseUtils.getListData(
                    userInternalClient.batchGetUsers(new UserBatchQueryRequest(batch)))) {
                result.putIfAbsent(item.id(), item);
            }
        }
        return result;
    }

    public Map<Long, AnimeInternalSummaryDTO> batchGetAnimes(Collection<Long> ids) {
        List<Long> distinctIds = distinctNonNull(ids);
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AnimeInternalSummaryDTO> result = new HashMap<>(distinctIds.size());
        for (int start = 0; start < distinctIds.size(); start += CommentConstants.BATCH_MAX_SIZE) {
            List<Long> batch = distinctIds.subList(
                    start, Math.min(start + CommentConstants.BATCH_MAX_SIZE, distinctIds.size()));
            for (AnimeInternalSummaryDTO item : ResponseUtils.getListData(
                    animeInternalClient.batchGetAnimes(new AnimeBatchQueryRequest(batch)))) {
                result.putIfAbsent(item.id(), item);
            }
        }
        return result;
    }

    public Map<Long, EpisodeInternalSummaryDTO> batchGetEpisodes(Collection<Long> ids) {
        List<Long> distinctIds = distinctNonNull(ids);
        if (distinctIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, EpisodeInternalSummaryDTO> result = new HashMap<>(distinctIds.size());
        for (int start = 0; start < distinctIds.size(); start += CommentConstants.BATCH_MAX_SIZE) {
            List<Long> batch = distinctIds.subList(
                    start, Math.min(start + CommentConstants.BATCH_MAX_SIZE, distinctIds.size()));
            for (EpisodeInternalSummaryDTO item : ResponseUtils.getListData(
                    episodeInternalClient.batchGetEpisodes(new EpisodeBatchQueryRequest(batch)))) {
                result.putIfAbsent(item.id(), item);
            }
        }
        return result;
    }

    private List<Long> distinctNonNull(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream().filter(id -> id != null).distinct().toList();
    }
}
