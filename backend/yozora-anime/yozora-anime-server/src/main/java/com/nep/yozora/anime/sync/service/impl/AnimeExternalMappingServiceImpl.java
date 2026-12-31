package com.nep.yozora.anime.sync.service.impl;

import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.constants.AnimeApiCode;
import com.nep.yozora.anime.catalog.mapper.AnimeMapper;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.sync.mapper.AnimeExternalMappingMapper;
import com.nep.yozora.anime.sync.mapper.EpisodeExternalMappingMapper;
import com.nep.yozora.anime.sync.model.dto.SaveExternalMappingRequest;
import com.nep.yozora.anime.sync.model.dto.UpdateExternalAutoSyncRequest;
import com.nep.yozora.anime.sync.model.entity.AnimeExternalMapping;
import com.nep.yozora.anime.sync.model.entity.EpisodeExternalMapping;
import com.nep.yozora.anime.sync.model.enums.ExternalSource;
import com.nep.yozora.anime.sync.model.vo.AnimeExternalMappingVO;
import com.nep.yozora.anime.sync.provider.AnimeSourceProvider;
import com.nep.yozora.anime.sync.provider.AnimeSourceProviderRegistry;
import com.nep.yozora.anime.sync.service.AnimeExternalMappingService;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AnimeExternalMappingServiceImpl implements AnimeExternalMappingService {

    private final AnimeSourceProviderRegistry providerRegistry;
    private final AnimeExternalMappingMapper animeExternalMappingMapper;
    private final EpisodeExternalMappingMapper episodeExternalMappingMapper;
    private final AnimeMapper animeMapper;
    private final TransactionTemplate transactionTemplate;

    @Override
    public AnimeExternalMappingVO getMapping(Long animeId, ExternalSource source) {
        requireActiveAnimeExists(animeId);
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        AnimeExternalMapping mapping = animeExternalMappingMapper.selectOne(
                new LambdaQueryWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getAnimeId, animeId)
                        .eq(AnimeExternalMapping::getSource, resolved));
        if (mapping == null) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
        }
        return AnimeExternalMappingVO.of(mapping);
    }

    @Override
    public AnimeExternalMappingVO saveMapping(Long animeId, SaveExternalMappingRequest request) {
        ExternalSource source = request.resolvedSource();
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        String externalId = provider.normalizeExternalId(request.externalId());
        String externalUrl = StringUtils.hasText(request.externalUrl())
                ? request.externalUrl().strip()
                : defaultExternalUrl(source, externalId);
        boolean autoSyncEnabled = request.resolvedAutoSyncEnabled();

        try {
            AnimeExternalMapping saved = transactionTemplate.execute(status -> {
                lockActiveAnime(animeId);
                // 校验该规范化外部条目未被其他番剧绑定
                AnimeExternalMapping occupied = animeExternalMappingMapper.selectOne(
                        new LambdaQueryWrapper<AnimeExternalMapping>()
                                .eq(AnimeExternalMapping::getSource, source)
                                .eq(AnimeExternalMapping::getExternalId, externalId));
                if (occupied != null && !Objects.equals(occupied.getAnimeId(), animeId)) {
                    throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
                }

                AnimeExternalMapping existing = animeExternalMappingMapper.selectOne(
                        new LambdaQueryWrapper<AnimeExternalMapping>()
                                .eq(AnimeExternalMapping::getAnimeId, animeId)
                                .eq(AnimeExternalMapping::getSource, source));
                if (existing == null) {
                    AnimeExternalMapping created = new AnimeExternalMapping();
                    created.setAnimeId(animeId);
                    created.setSource(source);
                    created.setExternalId(externalId);
                    created.setExternalUrl(externalUrl);
                    created.setAutoSyncEnabled(autoSyncEnabled);
                    animeExternalMappingMapper.insert(created);
                    return created;
                }

                boolean externalChanged = !Objects.equals(existing.getExternalId(), externalId);
                LambdaUpdateWrapper<AnimeExternalMapping> update = new LambdaUpdateWrapper<AnimeExternalMapping>()
                        .eq(AnimeExternalMapping::getId, existing.getId())
                        .set(AnimeExternalMapping::getExternalId, externalId)
                        .set(AnimeExternalMapping::getExternalUrl, externalUrl)
                        .set(AnimeExternalMapping::getAutoSyncEnabled, autoSyncEnabled)
                        .set(AnimeExternalMapping::getUpdatedAt, TimeUtils.utcNow());
                if (externalChanged) {
                    update.set(AnimeExternalMapping::getLastSyncStatus, null)
                            .set(AnimeExternalMapping::getLastSyncError, null)
                            .set(AnimeExternalMapping::getLastSyncedAt, null);
                }
                animeExternalMappingMapper.update(null, update);

                if (externalChanged) {
                    episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                            .eq(EpisodeExternalMapping::getAnimeId, animeId)
                            .eq(EpisodeExternalMapping::getSource, source));
                }
                return animeExternalMappingMapper.selectById(existing.getId());
            });
            return AnimeExternalMappingVO.of(saved);
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(AnimeApiCode.EXTERNAL_ANIME_ALREADY_IMPORTED);
        }
    }

    @Override
    public AnimeExternalMappingVO updateAutoSync(Long animeId, UpdateExternalAutoSyncRequest request) {
        ExternalSource source = request.resolvedSource();
        AnimeSourceProvider provider = providerRegistry.getRequired(source);
        String externalId = provider.normalizeExternalId(request.externalId());
        boolean autoSyncEnabled = Boolean.TRUE.equals(request.autoSyncEnabled());

        AnimeExternalMapping updated = transactionTemplate.execute(status -> {
            lockActiveAnime(animeId);
            int rows = animeExternalMappingMapper.update(null, new LambdaUpdateWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getAnimeId, animeId)
                    .eq(AnimeExternalMapping::getSource, source)
                    .eq(AnimeExternalMapping::getExternalId, externalId)
                    .set(AnimeExternalMapping::getAutoSyncEnabled, autoSyncEnabled)
                    .set(AnimeExternalMapping::getUpdatedAt, TimeUtils.utcNow()));
            if (rows == 0) {
                throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND, "外源映射已变更或已解绑，请刷新后重试");
            }
            return animeExternalMappingMapper.selectOne(new LambdaQueryWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getAnimeId, animeId)
                    .eq(AnimeExternalMapping::getSource, source));
        });
        return AnimeExternalMappingVO.of(updated);
    }

    @Override
    public void deleteMapping(Long animeId, ExternalSource source) {
        ExternalSource resolved = source != null ? source : ExternalSource.BANGUMI;
        transactionTemplate.executeWithoutResult(status -> {
            lockActiveAnime(animeId);
            int deleted = animeExternalMappingMapper.delete(new LambdaQueryWrapper<AnimeExternalMapping>()
                    .eq(AnimeExternalMapping::getAnimeId, animeId)
                    .eq(AnimeExternalMapping::getSource, resolved));
            if (deleted == 0) {
                throw new BusinessException(AnimeApiCode.EXTERNAL_MAPPING_NOT_FOUND);
            }
            episodeExternalMappingMapper.delete(new LambdaQueryWrapper<EpisodeExternalMapping>()
                    .eq(EpisodeExternalMapping::getAnimeId, animeId)
                    .eq(EpisodeExternalMapping::getSource, resolved));
        });
    }

    private void lockActiveAnime(Long animeId) {
        Anime locked = animeMapper.selectOne(new LambdaQueryWrapper<Anime>()
                .select(Anime::getId)
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt)
                .last("FOR UPDATE"));
        if (locked == null) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
    }

    private void requireActiveAnimeExists(Long animeId) {
        if (!animeMapper.exists(new LambdaQueryWrapper<Anime>()
                .eq(Anime::getId, animeId)
                .isNull(Anime::getDeletedAt))) {
            throw new BusinessException(AnimeApiCode.ANIME_NOT_FOUND);
        }
    }

    private String defaultExternalUrl(ExternalSource source, String externalId) {
        return switch (source) {
            case BANGUMI -> "https://bgm.tv/subject/" + externalId;
        };
    }
}
