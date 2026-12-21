package com.nep.yozora.anime.sync.listener;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.common.event.AnimesDeletedEvent;
import com.nep.yozora.anime.common.event.EpisodesDeletedEvent;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 番剧与分集逻辑删除同步清理监听器（与主删除操作同事务执行，释放外源唯一映射以便后续重新导入）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExternalMappingCleanupListener {

    private final AnimeExternalMappingMapper animeExternalMappingMapper;
    private final EpisodeExternalMappingMapper episodeExternalMappingMapper;

    @EventListener
    public void onAnimesDeleted(AnimesDeletedEvent event) {
        if (event == null || event.animeIds() == null || event.animeIds().isEmpty()) {
            return;
        }
        int animeRemoved = animeExternalMappingMapper.delete(new LambdaQueryWrapper<AnimeExternalMapping>()
                .in(AnimeExternalMapping::getAnimeId, event.animeIds()));
        int episodeRemoved = episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                .in(EpisodeExternalMapping::getAnimeId, event.animeIds()));
        if (animeRemoved > 0 || episodeRemoved > 0) {
            log.info("番剧逻辑删除同步清理外部源映射: animeCount={}, animeMappings={}, episodeMappings={}",
                    event.animeIds().size(), animeRemoved, episodeRemoved);
        }
    }

    @EventListener
    public void onEpisodesDeleted(EpisodesDeletedEvent event) {
        if (event == null || event.episodeIds() == null || event.episodeIds().isEmpty()) {
            return;
        }
        int removed = episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                .in(EpisodeExternalMapping::getEpisodeId, event.episodeIds()));
        if (removed > 0) {
            log.info("分集逻辑删除同步清理外部源映射: episodeCount={}, mappings={}",
                    event.episodeIds().size(), removed);
        }
    }
}
