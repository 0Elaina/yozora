package com.nep.yozora.interaction.danmaku.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.danmaku.config.InteractionDanmakuProperties;
import com.nep.yozora.interaction.danmaku.constants.DanmakuConstants;
import com.nep.yozora.interaction.danmaku.mapper.DanmakuMapper;
import com.nep.yozora.interaction.danmaku.model.dto.SendDanmakuRequest;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuVO;
import com.nep.yozora.interaction.danmaku.service.DanmakuService;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DanmakuServiceImpl implements DanmakuService {

    private final DanmakuMapper danmakuMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final EpisodeInternalClient episodeInternalClient;
    private final InteractionDanmakuProperties interactionDanmakuProperties;
    private final TransactionTemplate transactionTemplate;

    /**
     * 按分集拉取最新 N 条正常弹幕并按时间轴正序返回
     *
     * @param episodeId     分集 ID
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 时间轴弹幕列表
     */
    @Override
    public List<DanmakuVO> listEpisodeDanmakus(Long episodeId, Long currentUserId) {
        List<Danmaku> danmakus = danmakuMapper.selectLatestNormalByEpisode(
                episodeId, interactionDanmakuProperties.maxFetchSize());
        return danmakus.stream()
                .map(item -> DanmakuVO.of(item, currentUserId))
                .toList();
    }

    /**
     * 普通用户向指定可播分集发送弹幕
     *
     * @param userId    发送者用户 ID
     * @param episodeId 分集 ID
     * @param request   发送弹幕请求参数
     * @return 新建弹幕视图
     */
    @Override
    public DanmakuVO sendDanmaku(Long userId, Long episodeId, SendDanmakuRequest request) {
        // 事务外校验目标分集存在、可播且具备有效视频时长
        ApiResponse<EpisodeInternalSummaryDTO> response = episodeInternalClient.getEpisode(episodeId);
        EpisodeInternalSummaryDTO episode = response != null ? response.data() : null;
        if (episode == null
                || !episode.playable()
                || episode.durationSeconds() == null
                || episode.durationSeconds() <= 0) {
            throw new BusinessException(InteractionApiCode.DANMAKU_EPISODE_UNAVAILABLE);
        }

        // 钳制弹幕时间点不超过分集总时长，并规范化模式、颜色与正文
        int maxTimeMs = (int) Math.min((long) episode.durationSeconds() * 1000L, Integer.MAX_VALUE);
        int clampedTimeMs = Math.min(request.timeMs(), maxTimeMs);
        DanmakuMode mode = request.mode() != null ? request.mode() : DanmakuMode.SCROLL;
        String color = request.color() != null
                ? request.color().toUpperCase(Locale.ROOT)
                : DanmakuConstants.DEFAULT_COLOR;
        String content = request.content().strip();

        Danmaku danmaku = new Danmaku();
        danmaku.setAnimeId(episode.animeId());
        danmaku.setEpisodeId(episodeId);
        danmaku.setUserId(userId);
        danmaku.setTimeMs(clampedTimeMs);
        danmaku.setMode(mode);
        danmaku.setColor(color);
        danmaku.setContent(content);
        danmaku.setStatus(DanmakuStatus.NORMAL);

        // 本地短事务内写入弹幕并原子递增番剧可见弹幕总数
        OffsetDateTime now = TimeUtils.utcNow();
        transactionTemplate.executeWithoutResult(status -> {
            danmakuMapper.insert(danmaku);
            animeStatsMapper.incrementDanmakuCount(episode.animeId(), 1, now);
        });

        return DanmakuVO.of(danmaku, userId);
    }

    /**
     * 普通用户逻辑删除本人发送的可见弹幕
     *
     * @param userId    当前普通用户 ID
     * @param danmakuId 弹幕 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnDanmaku(Long userId, Long danmakuId) {
        // 仅允许操作当前处于 NORMAL 状态的弹幕，已隐藏或已删除对 C 端视同不存在
        Danmaku danmaku = danmakuMapper.selectById(danmakuId);
        if (danmaku == null || danmaku.getStatus() != DanmakuStatus.NORMAL) {
            throw new BusinessException(InteractionApiCode.DANMAKU_NOT_FOUND);
        }
        if (!userId.equals(danmaku.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权删除他人发送的弹幕");
        }

        // 条件更新确保并发重复删除时不重复扣减番剧可见弹幕数
        OffsetDateTime now = TimeUtils.utcNow();
        int updated = danmakuMapper.update(null, new LambdaUpdateWrapper<Danmaku>()
                .set(Danmaku::getStatus, DanmakuStatus.DELETED)
                .set(Danmaku::getUpdatedAt, now)
                .eq(Danmaku::getId, danmakuId)
                .eq(Danmaku::getUserId, userId)
                .eq(Danmaku::getStatus, DanmakuStatus.NORMAL));
        if (updated == 0) {
            throw new BusinessException(InteractionApiCode.DANMAKU_NOT_FOUND);
        }
        animeStatsMapper.decrementDanmakuCount(danmaku.getAnimeId(), 1, now);
    }
}
