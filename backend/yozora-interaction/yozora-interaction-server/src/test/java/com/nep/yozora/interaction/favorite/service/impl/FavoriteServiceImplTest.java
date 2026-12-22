package com.nep.yozora.interaction.favorite.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.favorite.mapper.UserFavoriteMapper;
import com.nep.yozora.interaction.favorite.model.entity.UserFavorite;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceImplTest {

    @Mock
    private UserFavoriteMapper favoriteMapper;
    @Mock
    private AnimeStatsMapper animeStatsMapper;
    @Mock
    private AnimeInternalClient animeInternalClient;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private FavoriteServiceImpl favoriteService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), UserFavorite.class);
    }

    @BeforeEach
    void setUp() {
        favoriteService = new FavoriteServiceImpl(
                favoriteMapper, animeStatsMapper, animeInternalClient, transactionTemplate, interactionEventPublisher);
    }

    @Test
    void addFavoriteRejectsUnavailableAnime() {
        AnimeInternalSummaryDTO offline = AnimeInternalSummaryDTO.builder().id(100L).available(false).build();
        when(animeInternalClient.getAnime(100L)).thenReturn(ApiResponse.success(offline));

        assertThatThrownBy(() -> favoriteService.addFavorite(10L, 100L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.FAVORITE_ANIME_UNAVAILABLE);
        verify(favoriteMapper, never()).insertIgnore(any(), any(), any());
    }

    @Test
    void addFavoriteIncrementsStatsAndPublishesEventOnlyWhenNewlyInserted() {
        AnimeInternalSummaryDTO available = AnimeInternalSummaryDTO.builder().id(100L).available(true).build();
        when(animeInternalClient.getAnime(100L)).thenReturn(ApiResponse.success(available));
        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        when(favoriteMapper.insertIgnore(eq(10L), eq(100L), any())).thenReturn(1, 0);

        favoriteService.addFavorite(10L, 100L);
        favoriteService.addFavorite(10L, 100L);

        verify(animeStatsMapper).incrementFavoriteCount(eq(100L), any());
        verify(interactionEventPublisher).publishAnimeStatsChangedQuietly(100L);
    }

    @Test
    void removeFavoriteAllowsUnfavoritingOfflineAnimeWithoutRemoteCheck() {
        when(favoriteMapper.delete(any())).thenReturn(1);

        favoriteService.removeFavorite(10L, 999L);

        verify(animeInternalClient, never()).getAnime(any());
        verify(animeStatsMapper).decrementFavoriteCount(eq(999L), any());
        verify(interactionEventPublisher).publishAnimeStatsChangedQuietly(999L);
    }
}
