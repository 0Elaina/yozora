package com.nep.yozora.anime.episode.service.impl;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.anime.common.config.properties.AnimeCacheProperties;
import com.nep.yozora.anime.episode.constants.EpisodeRedisConstants;
import com.nep.yozora.anime.episode.mapper.EpisodeMapper;
import com.nep.yozora.anime.episode.mapper.EpisodeVideoMapper;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.entity.EpisodeVideo;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.episode.model.enums.EpisodeVideoStatus;
import com.nep.yozora.anime.episode.model.vo.EpisodePlayVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoVO;
import com.nep.yozora.anime.episode.model.vo.EpisodeVideoVariantVO;
import com.nep.yozora.anime.episode.service.EpisodeVideoQueryService;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.redis.helper.RedisHelper;
import com.nep.yozora.common.web.file.FileUrlResolver;
import com.nep.yozora.file.api.model.dto.VideoHlsVariantDTO;

import lombok.RequiredArgsConstructor;

/**
 * 分集视频查询服务实现
 */
@Service
@RequiredArgsConstructor
public class EpisodeVideoServiceImpl implements EpisodeVideoQueryService {
    private final EpisodeMapper episodeMapper;
    private final AnimeMapper animeMapper;
    private final EpisodeVideoMapper episodeVideoMapper;
    private final RedisHelper redisHelper;
    private final AnimeCacheProperties animeCacheProperties;
    private final FileUrlResolver fileUrlResolver;

    /**
     * 获取公开分集播放信息，优先读取缓存，未命中时查询已发布分集及就绪视频并回填缓存
     *
     * @param episodeId 分集 ID
     * @return 分集播放信息
     */
    @Override
    public EpisodePlayVO getPublicEpisodePlayInfo(Long episodeId) {
        // 优先从缓存读取播放信息
        String cacheKey = EpisodeRedisConstants.playKey(episodeId);
        Optional<EpisodePlayVO> playOpt = redisHelper.getJson(cacheKey, EpisodePlayVO.class);
        if (playOpt.isPresent()) {
            return playOpt.get();
        }

        // 查询未删除且已发布的分集
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getAnimeId, Episode::getActiveVideoId)
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt)
                .eq(Episode::getPublishStatus, EpisodePublishStatus.PUBLISHED));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 校验所属番剧未删除且已发布，避免暴露未上架番剧下的分集状态
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, episode.getAnimeId())
                .isNull(Anime::getDeletedAt)
                .eq(Anime::getPublishStatus, PublishStatus.PUBLISHED))) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 分集已上架但尚未绑定生效视频时返回未就绪错误，不写入正常缓存
        if (episode.getActiveVideoId() == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_READY);
        }

        // 查询当前生效且已就绪的分集视频并校验主播放清单
        EpisodeVideo episodeVideo = episodeVideoMapper.selectOne(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getId, episode.getActiveVideoId())
                .eq(EpisodeVideo::getStatus, EpisodeVideoStatus.READY)
                .isNull(EpisodeVideo::getDeletedAt));
        if (episodeVideo == null || !StringUtils.hasText(episodeVideo.getMasterPlaylistKey())) {
            throw new BusinessException(AnimeApiCode.EPISODE_VIDEO_NOT_READY);
        }

        // 解析主播放清单与各清晰度分支的公开地址
        String masterUrl = fileUrlResolver.resolvePublicUrl(episodeVideo.getMasterPlaylistKey());
        List<VideoHlsVariantDTO> variants = episodeVideo.getVariants();
        List<EpisodeVideoVariantVO> episodeVariants = variants == null || variants.isEmpty()
                ? List.of()
                : variants.stream()
                        .map(variant -> EpisodeVideoVariantVO.of(
                                variant,
                                fileUrlResolver.resolvePublicUrl(variant.playlistKey())))
                        .toList();

        // 组装播放信息并回填缓存
        EpisodePlayVO playVO = EpisodePlayVO.of(episode, episodeVideo, masterUrl, episodeVariants);
        redisHelper.setJson(cacheKey, playVO, animeCacheProperties.detailTtl());
        return playVO;
    }

    /**
     * 查询管理端指定分集下未废弃的视频版本列表
     *
     * @param episodeId 分集 ID
     * @return 按创建时间倒序排列的分集视频版本列表
     */
    @Override
    public List<EpisodeVideoVO> listManageVideos(Long episodeId) {
        // 校验分集与所属番剧存在且未删除
        Episode episode = episodeMapper.selectOne(new LambdaQueryWrapper<Episode>()
                .select(Episode::getId, Episode::getAnimeId, Episode::getActiveVideoId)
                .eq(Episode::getId, episodeId)
                .isNull(Episode::getDeletedAt));
        if (episode == null) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, episode.getAnimeId())
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.EPISODE_NOT_FOUND);
        }

        // 查询该分集下所有未废弃的视频版本（命中 idx_episode_videos_episode_list）
        List<EpisodeVideo> videos = episodeVideoMapper.selectList(new LambdaQueryWrapper<EpisodeVideo>()
                .eq(EpisodeVideo::getEpisodeId, episodeId)
                .isNull(EpisodeVideo::getDeletedAt)
                .orderByDesc(EpisodeVideo::getCreatedAt)
                .orderByDesc(EpisodeVideo::getId));

        return videos.stream().map(video -> {
            boolean active = video.getId().equals(episode.getActiveVideoId());
            String masterUrl = fileUrlResolver.resolvePublicUrl(video.getMasterPlaylistKey());
            List<VideoHlsVariantDTO> rawVariants = video.getVariants();
            List<EpisodeVideoVariantVO> variantVOs = rawVariants == null || rawVariants.isEmpty()
                    ? List.of()
                    : rawVariants.stream()
                            .map(variant -> EpisodeVideoVariantVO.of(
                                    variant,
                                    fileUrlResolver.resolvePublicUrl(variant.playlistKey())))
                            .toList();
            return EpisodeVideoVO.of(video, active, masterUrl, variantVOs);
        }).toList();
    }
}
