package com.nep.yozora.interaction.danmaku.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.danmaku.config.InteractionDanmakuProperties;
import com.nep.yozora.interaction.danmaku.mapper.DanmakuMapper;
import com.nep.yozora.interaction.danmaku.model.dto.SendDanmakuRequest;
import com.nep.yozora.interaction.danmaku.model.entity.Danmaku;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuVO;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;

@ExtendWith(MockitoExtension.class)
class DanmakuServiceImplTest {

    @Mock
    private DanmakuMapper danmakuMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private EpisodeInternalClient episodeInternalClient;

    @Mock
    private TransactionTemplate transactionTemplate;

    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private DanmakuServiceImpl danmakuService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Danmaku.class);
    }

    @BeforeEach
    void setUp() {
        danmakuService = new DanmakuServiceImpl(
                danmakuMapper,
                animeStatsMapper,
                episodeInternalClient,
                new InteractionDanmakuProperties(3000),
                transactionTemplate,
                interactionEventPublisher);
    }

    @Test
    void listEpisodeDanmakusMarksMineOnlyForMatchingUser() {
        Danmaku first = createDanmaku(101L, 10L, 20L, 1001L, DanmakuStatus.NORMAL);
        Danmaku second = createDanmaku(102L, 10L, 20L, 1002L, DanmakuStatus.NORMAL);
        when(danmakuMapper.selectLatestNormalByEpisode(20L, 3000)).thenReturn(List.of(first, second));

        List<DanmakuVO> loggedInList = danmakuService.listEpisodeDanmakus(20L, 1001L);
        assertThat(loggedInList).extracting(DanmakuVO::id).containsExactly("101", "102");
        assertThat(loggedInList).extracting(DanmakuVO::mine).containsExactly(true, false);

        List<DanmakuVO> guestList = danmakuService.listEpisodeDanmakus(20L, null);
        assertThat(guestList).extracting(DanmakuVO::mine).containsExactly(false, false);
    }

    @Test
    void sendDanmakuClampsTimeNormalizesFieldsAndIncrementsStats() {
        EpisodeInternalSummaryDTO episode = EpisodeInternalSummaryDTO.builder()
                .id(20L)
                .animeId(10L)
                .episodeType(EpisodeType.MAIN)
                .episodeNumber("1")
                .title("第一话")
                .durationSeconds(120)
                .available(true)
                .playable(true)
                .build();
        when(episodeInternalClient.getEpisode(20L)).thenReturn(ApiResponse.success(episode));
        doAnswer(invocation -> {
            Consumer<TransactionStatus> callback = invocation.getArgument(0);
            callback.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        when(danmakuMapper.insert(any(Danmaku.class))).thenAnswer(invocation -> {
            Danmaku target = invocation.getArgument(0);
            target.setId(9001L);
            target.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
            return 1;
        });

        SendDanmakuRequest request = new SendDanmakuRequest(999_999, null, "#a1b2c3", "  前方高能  ");
        DanmakuVO result = danmakuService.sendDanmaku(1001L, 20L, request);

        ArgumentCaptor<Danmaku> captor = ArgumentCaptor.forClass(Danmaku.class);
        verify(danmakuMapper).insert(captor.capture());
        Danmaku saved = captor.getValue();
        assertThat(saved.getAnimeId()).isEqualTo(10L);
        assertThat(saved.getEpisodeId()).isEqualTo(20L);
        assertThat(saved.getUserId()).isEqualTo(1001L);
        assertThat(saved.getTimeMs()).isEqualTo(120_000);
        assertThat(saved.getMode()).isEqualTo(DanmakuMode.SCROLL);
        assertThat(saved.getColor()).isEqualTo("#A1B2C3");
        assertThat(saved.getContent()).isEqualTo("前方高能");
        assertThat(saved.getStatus()).isEqualTo(DanmakuStatus.NORMAL);
        verify(animeStatsMapper).incrementDanmakuCount(eq(10L), eq(1), any(OffsetDateTime.class));

        assertThat(result.id()).isEqualTo("9001");
        assertThat(result.timeMs()).isEqualTo(120_000);
        assertThat(result.color()).isEqualTo("#A1B2C3");
        assertThat(result.mine()).isTrue();
    }

    @Test
    void sendDanmakuRejectsUnplayableEpisodeWithoutWritingDatabase() {
        EpisodeInternalSummaryDTO episode = EpisodeInternalSummaryDTO.builder()
                .id(20L)
                .animeId(10L)
                .durationSeconds(120)
                .available(true)
                .playable(false)
                .build();
        when(episodeInternalClient.getEpisode(20L)).thenReturn(ApiResponse.success(episode));

        SendDanmakuRequest request = new SendDanmakuRequest(1000, DanmakuMode.TOP, "#FFFFFF", "测试弹幕");
        assertThatThrownBy(() -> danmakuService.sendDanmaku(1001L, 20L, request))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.DANMAKU_EPISODE_UNAVAILABLE);

        verify(danmakuMapper, never()).insert(any(Danmaku.class));
        verify(animeStatsMapper, never()).incrementDanmakuCount(any(), any(Integer.class), any());
    }

    @Test
    void deleteOwnDanmakuUpdatesStatusAndDecrementsStats() {
        Danmaku danmaku = createDanmaku(101L, 10L, 20L, 1001L, DanmakuStatus.NORMAL);
        when(danmakuMapper.selectById(101L)).thenReturn(danmaku);
        when(danmakuMapper.update(isNull(), any())).thenReturn(1);

        danmakuService.deleteOwnDanmaku(1001L, 101L);

        verify(animeStatsMapper).decrementDanmakuCount(eq(10L), eq(1), any(OffsetDateTime.class));
    }

    @Test
    void deleteOwnDanmakuRejectsOtherUserOrHiddenOrConcurrentMissing() {
        Danmaku others = createDanmaku(101L, 10L, 20L, 2002L, DanmakuStatus.NORMAL);
        when(danmakuMapper.selectById(101L)).thenReturn(others);
        assertThatThrownBy(() -> danmakuService.deleteOwnDanmaku(1001L, 101L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(ApiCode.FORBIDDEN);

        Danmaku hidden = createDanmaku(102L, 10L, 20L, 1001L, DanmakuStatus.HIDDEN);
        when(danmakuMapper.selectById(102L)).thenReturn(hidden);
        assertThatThrownBy(() -> danmakuService.deleteOwnDanmaku(1001L, 102L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.DANMAKU_NOT_FOUND);

        Danmaku mine = createDanmaku(103L, 10L, 20L, 1001L, DanmakuStatus.NORMAL);
        when(danmakuMapper.selectById(103L)).thenReturn(mine);
        when(danmakuMapper.update(isNull(), any())).thenReturn(0);
        assertThatThrownBy(() -> danmakuService.deleteOwnDanmaku(1001L, 103L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.DANMAKU_NOT_FOUND);

        verify(animeStatsMapper, never()).decrementDanmakuCount(any(), any(Integer.class), any());
    }

    private Danmaku createDanmaku(Long id, Long animeId, Long episodeId, Long userId, DanmakuStatus status) {
        Danmaku danmaku = new Danmaku();
        danmaku.setId(id);
        danmaku.setAnimeId(animeId);
        danmaku.setEpisodeId(episodeId);
        danmaku.setUserId(userId);
        danmaku.setTimeMs(5000);
        danmaku.setMode(DanmakuMode.SCROLL);
        danmaku.setColor("#FFFFFF");
        danmaku.setContent("测试内容");
        danmaku.setStatus(status);
        danmaku.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        return danmaku;
    }
}
