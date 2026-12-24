package com.nep.yozora.anime.episode.service.impl;

import java.time.OffsetDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.service.EpisodeVideoSyncService;
import com.nep.yozora.anime.episode.support.EpisodeCacheHelper;
import com.nep.yozora.anime.episode.support.EpisodeVideoOutboxHelper;
import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;
import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 分集视频转码终态同步服务实现
 * 基于 (videoId, attempt) 围栏版本号与 PROCESSING 原子状态守卫实现幂等、防超时迟到回调抢占，
 * 成功时行锁分集无缝切换生效播放源，并将未被采纳的迟到成功产物子目录交由清理 Outbox 回收
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EpisodeVideoSyncServiceImpl implements EpisodeVideoSyncService {
    private final EpisodeVideoMapper episodeVideoMapper;
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeCacheHelper episodeCacheHelper;
    private final EpisodeVideoOutboxHelper episodeVideoOutboxHelper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public void syncTranscodeResult(VideoTranscodeFinishedEvent event) {
        if (event == null
                || !NumberUtils.isPositive(event.videoId())
                || event.attempt() == null || event.attempt() <= 0
                || event.status() == null) {
            log.warn("忽略非法视频转码终态事件: event={}", event);
            return;
        }

        EpisodeVideo video = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                .select(EpisodeVideo::getId, EpisodeVideo::getEpisodeId, EpisodeVideo::getAttemptCount,
                        EpisodeVideo::getStatus, EpisodeVideo::getMasterPlaylistKey)
                .eq(EpisodeVideo::getId, event.videoId())
                .isNull(EpisodeVideo::getDeletedAt));
        if (video == null) {
            log.info("忽略已删除或不存在的分集视频转码事件: videoId={}, attempt={}", event.videoId(), event.attempt());
            cleanupUnadoptedHlsOutput(event, null);
            return;
        }
        if (!event.attempt().equals(video.getAttemptCount())) {
            log.info("忽略过期尝试版本的视频转码事件: videoId={}, eventAttempt={}, currentAttempt={}",
                    event.videoId(), event.attempt(), video.getAttemptCount());
            cleanupUnadoptedHlsOutput(event, video.getMasterPlaylistKey());
            return;
        }
        if (video.getStatus() != EpisodeVideoStatus.PROCESSING) {
            log.info("忽略非处理中状态的分集视频转码事件: videoId={}, attempt={}, currentStatus={}",
                    event.videoId(), event.attempt(), video.getStatus());
            cleanupUnadoptedHlsOutput(event, video.getMasterPlaylistKey());
            return;
        }

        OffsetDateTime now = TimeUtils.utcNow();
        OffsetDateTime finishedAt = event.finishedAt() != null ? event.finishedAt() : now;
        VideoHlsResultDTO hls = event.result();

        if (event.status() != VideoTranscodeStatus.SUCCEEDED
                || hls == null
                || !StringUtils.hasText(hls.masterPlaylistKey())) {
            String message;
            if (event.status() == VideoTranscodeStatus.SUCCEEDED) {
                message = "转码产物缺少有效的 HLS 主清单路径";
            } else {
                String limited = StrUtils.limit(event.errorMessage(), 1000);
                message = limited != null ? limited : "视频转码失败";
            }

            int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, video.getId())
                    .eq(EpisodeVideo::getAttemptCount, event.attempt())
                    .isNull(EpisodeVideo::getDeletedAt)
                    .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                    .set(EpisodeVideo::getStatus, EpisodeVideoStatus.FAILED)
                    .set(EpisodeVideo::getErrorMessage, message)
                    .set(EpisodeVideo::getFinishedAt, finishedAt)
                    .set(EpisodeVideo::getUpdatedAt, now));
            if (updated > 0) {
                log.warn("分集视频转码失败已回写: videoId={}, attempt={}, error={}",
                        video.getId(), event.attempt(), message);
            }
            return;
        }

        Episode activated = transactionTemplate.execute(status -> {
            Episode ep = episodeMapper.selectActiveByIdForUpdate(video.getEpisodeId());
            boolean epActive = ep != null && animeMapper.exists(new LambdaQueryWrapper<Anime>()
                    .eq(Anime::getId, ep.getAnimeId())
                    .isNull(Anime::getDeletedAt));

            int updated = episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                    .eq(EpisodeVideo::getId, video.getId())
                    .eq(EpisodeVideo::getAttemptCount, event.attempt())
                    .isNull(EpisodeVideo::getDeletedAt)
                    .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.PROCESSING)
                    .set(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                    .set(EpisodeVideo::getDurationSeconds, hls.durationSeconds())
                    .set(EpisodeVideo::getSourceWidth, hls.sourceWidth())
                    .set(EpisodeVideo::getSourceHeight, hls.sourceHeight())
                    .set(EpisodeVideo::getMasterPlaylistKey, hls.masterPlaylistKey())
                    .set(EpisodeVideo::getVariants, hls.variants(), PgJsonbTypeHandler.MAPPING)
                    .set(EpisodeVideo::getErrorMessage, null)
                    .set(EpisodeVideo::getFinishedAt, finishedAt)
                    .set(EpisodeVideo::getReplacedAt, epActive ? null : now)
                    .set(EpisodeVideo::getUpdatedAt, now));
            if (updated == 0) {
                EpisodeVideo latest = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                        .select(EpisodeVideo::getMasterPlaylistKey)
                        .eq(EpisodeVideo::getId, video.getId())
                        .isNull(EpisodeVideo::getDeletedAt));
                publishUnadoptedHlsCleanupInTx(event, latest != null ? latest.getMasterPlaylistKey() : null);
                return null;
            }
            if (!epActive) {
                return null;
            }

            if (ep.getActiveVideoId() != null && !ep.getActiveVideoId().equals(video.getId())) {
                episodeVideoMapper.update(null, new LambdaUpdateWrapper<EpisodeVideo>()
                        .eq(EpisodeVideo::getId, ep.getActiveVideoId())
                        .isNull(EpisodeVideo::getDeletedAt)
                        .set(EpisodeVideo::getReplacedAt, now)
                        .set(EpisodeVideo::getUpdatedAt, now));
            }

            episodeMapper.update(null, new LambdaUpdateWrapper<Episode>()
                    .eq(Episode::getId, ep.getId())
                    .isNull(Episode::getDeletedAt)
                    .set(Episode::getActiveVideoId, video.getId())
                    .set(Episode::getUpdatedAt, now));
            return ep;
        });

        if (activated != null) {
            if (activated.getPublishStatus() == EpisodePublishStatus.PUBLISHED) {
                episodeCacheHelper.evictByAnime(activated.getAnimeId(), List.of(activated.getId()), false);
            }
            log.info("同步分集视频转码成功并切换生效源完成: episodeId={}, videoId={}, attempt={}",
                    activated.getId(), video.getId(), event.attempt());
        }
    }

    private void cleanupUnadoptedHlsOutput(VideoTranscodeFinishedEvent event, String adoptedMasterPlaylistKey) {
        String executionPrefix = resolveUnadoptedExecutionPrefix(event, adoptedMasterPlaylistKey);
        if (executionPrefix == null) {
            return;
        }
        transactionTemplate.executeWithoutResult(status ->
                episodeVideoOutboxHelper.publishMediaCleanupRequested(List.of(), List.of(executionPrefix)));
        log.info("已将未采纳的迟到 HLS 转码产物写入清理 Outbox: videoId={}, attempt={}, executionPrefix={}",
                event.videoId(), event.attempt(), executionPrefix);
    }

    private void publishUnadoptedHlsCleanupInTx(VideoTranscodeFinishedEvent event, String adoptedMasterPlaylistKey) {
        String executionPrefix = resolveUnadoptedExecutionPrefix(event, adoptedMasterPlaylistKey);
        if (executionPrefix == null) {
            return;
        }
        episodeVideoOutboxHelper.publishMediaCleanupRequested(List.of(), List.of(executionPrefix));
        log.info("并发更新未采纳，已将多余 HLS 转码产物写入清理 Outbox: videoId={}, attempt={}, executionPrefix={}",
                event.videoId(), event.attempt(), executionPrefix);
    }

    private String resolveUnadoptedExecutionPrefix(VideoTranscodeFinishedEvent event, String adoptedMasterPlaylistKey) {
        if (event.status() != VideoTranscodeStatus.SUCCEEDED || event.result() == null) {
            return null;
        }
        String rawMasterKey = event.result().masterPlaylistKey();
        if (!StringUtils.hasText(rawMasterKey)) {
            return null;
        }
        String normalizedMasterKey = rawMasterKey.strip();
        // 与当前已被采纳的主清单相同时说明是重复终态投递，严禁删除在线播放产物
        if (normalizedMasterKey.equals(adoptedMasterPlaylistKey)) {
            return null;
        }
        int lastSlash = normalizedMasterKey.lastIndexOf('/');
        if (lastSlash <= 0) {
            return null;
        }
        String executionPrefix = normalizedMasterKey.substring(0, lastSlash + 1);
        // 仅回收不可变执行子目录（hls/yyyy/MM/<videoId>/<executionId>/），防止误删父目录
        String[] segments = executionPrefix.split("/");
        if (segments.length < 5 || !"hls".equals(segments[0])) {
            log.warn("跳过非执行子目录层级的未采纳 HLS 产物清理: videoId={}, masterPlaylistKey={}",
                    event.videoId(), normalizedMasterKey);
            return null;
        }
        return executionPrefix;
    }
}
