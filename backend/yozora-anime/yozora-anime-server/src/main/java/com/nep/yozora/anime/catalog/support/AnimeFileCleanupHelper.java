package com.nep.yozora.anime.catalog.support;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.file.api.helper.FileAssetHelper;

import lombok.RequiredArgsConstructor;

/**
 * 番剧关联图片资产无引用静默清理协作者（供管理端编辑删除与外源同步替换封面共同复用）
 */
@Component
@RequiredArgsConstructor
public class AnimeFileCleanupHelper {

    private final AnimeMapper animeMapper;
    private final FileAssetHelper fileAssetHelper;

    /**
     * 静默清理未被任何未逻辑删除番剧引用的封面或头图文件
     *
     * @param fileIds 待核查的文件 ID 集合
     */
    public void deleteUnreferencedFilesQuietly(Collection<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }
        Set<Long> pending = new HashSet<>(fileIds);
        pending.remove(null);
        if (pending.isEmpty()) {
            return;
        }

        List<Anime> referencedAnimes = animeMapper.selectList(new LambdaQueryWrapper<Anime>()
                .select(Anime::getCoverFileId, Anime::getBannerFileId)
                .isNull(Anime::getDeletedAt)
                .and(w -> w.in(Anime::getCoverFileId, pending)
                        .or()
                        .in(Anime::getBannerFileId, pending)));

        referencedAnimes.forEach(anime -> {
            pending.remove(anime.getCoverFileId());
            pending.remove(anime.getBannerFileId());
        });

        if (!pending.isEmpty()) {
            fileAssetHelper.deleteAllQuietly(pending);
        }
    }
}
