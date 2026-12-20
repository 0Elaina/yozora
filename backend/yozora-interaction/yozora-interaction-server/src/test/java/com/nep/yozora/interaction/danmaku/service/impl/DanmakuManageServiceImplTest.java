package com.nep.yozora.interaction.danmaku.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.danmaku.mapper.DanmakuMapper;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuAnimeDelta;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuPageQuery;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuManageItemVO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.user.api.client.UserInternalClient;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class DanmakuManageServiceImplTest {

    @Mock
    private DanmakuMapper danmakuMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private EpisodeInternalClient episodeInternalClient;

    @Mock
    private UserInternalClient userInternalClient;

    private DanmakuManageServiceImpl manageService;

    @BeforeEach
    void setUp() {
        manageService = new DanmakuManageServiceImpl(
                danmakuMapper,
                animeStatsMapper,
                animeInternalClient,
                episodeInternalClient,
                userInternalClient);
    }

    @Test
    void pageDanmakusEnrichesCrossServiceSummaries() {
        Danmaku item = new Danmaku();
        item.setId(501L);
        item.setAnimeId(10L);
        item.setEpisodeId(20L);
        item.setUserId(30L);
        item.setTimeMs(12000);
        item.setMode(DanmakuMode.SCROLL);
        item.setColor("#FFFFFF");
        item.setContent("好耶");
        item.setStatus(DanmakuStatus.NORMAL);
        item.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        item.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));

        Page<Danmaku> dbPage = new Page<>(1, 20, 1);
        dbPage.setRecords(List.of(item));
        when(danmakuMapper.selectPage(any(), any())).thenReturn(dbPage);
        when(animeInternalClient.batchGetAnimes(any())).thenReturn(ApiResponse.success(List.of(
                AnimeInternalSummaryDTO.builder().id(10L).title("葬送的芙莉莲").build())));
        when(episodeInternalClient.batchGetEpisodes(any())).thenReturn(ApiResponse.success(List.of(
                EpisodeInternalSummaryDTO.builder()
                        .id(20L)
                        .animeId(10L)
                        .episodeType(EpisodeType.MAIN)
                        .episodeNumber("1")
                        .title("冒险的终点")
                        .build())));
        when(userInternalClient.batchGetUsers(any())).thenReturn(ApiResponse.success(List.of(
                UserSummaryDTO.builder().id(30L).username("yozora_fan").nickname("夜空旅人").build())));

        PageResult<DanmakuManageItemVO> result = manageService.pageDanmakus(new DanmakuPageQuery());

        assertThat(result.total()).isEqualTo(1);
        assertThat(result.items()).hasSize(1);
        DanmakuManageItemVO vo = result.items().getFirst();
        assertThat(vo.id()).isEqualTo("501");
        assertThat(vo.animeTitle()).isEqualTo("葬送的芙莉莲");
        assertThat(vo.episodeNumber()).isEqualTo("1");
        assertThat(vo.episodeTitle()).isEqualTo("冒险的终点");
        assertThat(vo.username()).isEqualTo("yozora_fan");
        assertThat(vo.nickname()).isEqualTo("夜空旅人");
    }

    @Test
    void pageDanmakusRejectsDeletedStatusAndInvalidTimeRange() {
        DanmakuPageQuery deletedStatusQuery = new DanmakuPageQuery();
        deletedStatusQuery.setStatus(DanmakuStatus.DELETED);
        assertThatThrownBy(() -> manageService.pageDanmakus(deletedStatusQuery))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.VALIDATION_FAILED);

        DanmakuPageQuery invalidRangeQuery = new DanmakuPageQuery();
        invalidRangeQuery.setCreatedFrom(OffsetDateTime.parse("2026-12-20T10:00:00Z"));
        invalidRangeQuery.setCreatedTo(OffsetDateTime.parse("2026-12-20T09:00:00Z"));
        assertThatThrownBy(() -> manageService.pageDanmakus(invalidRangeQuery))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.VALIDATION_FAILED);
    }

    @Test
    void updateStatusHandlesHideRestoreIdempotencyAndNotFound() {
        Danmaku existing = new Danmaku();
        existing.setId(501L);
        existing.setAnimeId(10L);
        existing.setStatus(DanmakuStatus.NORMAL);
        when(danmakuMapper.selectById(501L)).thenReturn(existing);
        when(danmakuMapper.updateStatusReturningDeltas(eq(List.of(501L)), eq(DanmakuStatus.HIDDEN), any()))
                .thenReturn(List.of(createDelta(10L, 1, 1)));

        manageService.updateStatus(501L, DanmakuStatus.HIDDEN);
        verify(animeStatsMapper).batchDecrementDanmakuCount(
                eq(List.of(new AnimeCountDelta(10L, 1))), any(OffsetDateTime.class));

        // 同状态幂等直接返回
        existing.setStatus(DanmakuStatus.HIDDEN);
        manageService.updateStatus(501L, DanmakuStatus.HIDDEN);
        verify(danmakuMapper, never()).updateStatusReturningDeltas(eq(List.of(501L)), eq(DanmakuStatus.NORMAL), any());

        // 已逻辑删除记录返回 404
        existing.setStatus(DanmakuStatus.DELETED);
        assertThatThrownBy(() -> manageService.updateStatus(501L, DanmakuStatus.NORMAL))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.DANMAKU_NOT_FOUND);
    }

    @Test
    void batchUpdateStatusRestoresAcrossAnimesInSingleBatchStatsCall() {
        when(danmakuMapper.updateStatusReturningDeltas(eq(List.of(501L, 502L, 503L)), eq(DanmakuStatus.NORMAL), any()))
                .thenReturn(List.of(createDelta(10L, 2, 2), createDelta(11L, 1, 1)));

        manageService.batchUpdateStatus(List.of(501L, 502L, 503L, 501L), DanmakuStatus.NORMAL);

        verify(animeStatsMapper).batchIncrementDanmakuCount(
                eq(List.of(new AnimeCountDelta(10L, 2), new AnimeCountDelta(11L, 1))), any(OffsetDateTime.class));
    }

    @Test
    void deleteDanmakuDecrementsStatsOnlyForPreviouslyNormalRecords() {
        when(danmakuMapper.softDeleteReturningDeltas(eq(List.of(501L)), any())).thenReturn(List.of());
        assertThatThrownBy(() -> manageService.deleteDanmaku(501L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.DANMAKU_NOT_FOUND);

        // 番剧 10 删除 2 条且删前均已隐藏（normalCount=0），番剧 11 与 12 存在 NORMAL 记录应单次批量扣减
        when(danmakuMapper.softDeleteReturningDeltas(eq(List.of(601L, 602L, 603L)), any()))
                .thenReturn(List.of(createDelta(10L, 2, 0), createDelta(11L, 3, 2), createDelta(12L, 1, 1)));

        manageService.batchDeleteDanmakus(List.of(601L, 602L, 603L, 601L));

        verify(animeStatsMapper).batchDecrementDanmakuCount(
                eq(List.of(new AnimeCountDelta(11L, 2), new AnimeCountDelta(12L, 1))), any(OffsetDateTime.class));
    }

    private DanmakuAnimeDelta createDelta(Long animeId, int affectedCount, int normalCount) {
        DanmakuAnimeDelta delta = new DanmakuAnimeDelta();
        delta.setAnimeId(animeId);
        delta.setAffectedCount(affectedCount);
        delta.setNormalCount(normalCount);
        return delta;
    }
}
