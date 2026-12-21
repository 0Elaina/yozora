package com.nep.yozora.interaction.comment.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.EpisodeType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.CommentCountDelta;
import com.nep.yozora.interaction.comment.model.dto.CommentMutationDelta;
import com.nep.yozora.interaction.comment.model.dto.CommentPageQuery;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentManageItemVO;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class CommentManageServiceImplTest {

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private InternalSummarySupport internalSummarySupport;

    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private CommentManageServiceImpl manageService;

    @BeforeEach
    void setUp() {
        manageService = new CommentManageServiceImpl(
                commentMapper, animeStatsMapper, internalSummarySupport, interactionEventPublisher);
    }

    @Test
    void pageCommentsEnrichesAnimeEpisodeAndUsers() {
        Comment reply = new Comment();
        reply.setId(301L);
        reply.setAnimeId(10L);
        reply.setTargetType(CommentTargetType.EPISODE);
        reply.setTargetId(20L);
        reply.setRootId(300L);
        reply.setParentId(300L);
        reply.setReplyToUserId(1001L);
        reply.setUserId(1002L);
        reply.setContent("赞同楼主");
        reply.setReplyCount(0);
        reply.setLikeCount(2);
        reply.setStatus(CommentStatus.NORMAL);
        reply.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        reply.setUpdatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));

        Page<Comment> dbPage = new Page<>(1, 20, 1);
        dbPage.setRecords(List.of(reply));
        when(commentMapper.selectPage(any(), any())).thenReturn(dbPage);
        when(internalSummarySupport.batchGetAnimes(any())).thenReturn(Map.of(
                10L, AnimeInternalSummaryDTO.builder().id(10L).title("葬送的芙莉莲").build()));
        when(internalSummarySupport.batchGetEpisodes(any())).thenReturn(Map.of(
                20L, EpisodeInternalSummaryDTO.builder()
                        .id(20L).animeId(10L).episodeType(EpisodeType.MAIN).episodeNumber("1").title("冒险的终点").build()));
        when(internalSummarySupport.batchGetUsers(any())).thenReturn(Map.of(
                1001L, UserSummaryDTO.builder().id(1001L).username("user_a").nickname("楼主").build(),
                1002L, UserSummaryDTO.builder().id(1002L).username("user_b").nickname("回复者").build()));

        PageResult<CommentManageItemVO> result = manageService.pageComments(new CommentPageQuery());

        CommentManageItemVO vo = result.items().getFirst();
        assertThat(vo.animeTitle()).isEqualTo("葬送的芙莉莲");
        assertThat(vo.episodeNumber()).isEqualTo("1");
        assertThat(vo.username()).isEqualTo("user_b");
        assertThat(vo.replyToNickname()).isEqualTo("楼主");
    }

    @Test
    void batchUpdateStatusLocksRootsFirstAndSyncsCountsInBatch() {
        when(commentMapper.updateStatusReturningDeltas(eq(List.of(100L, 201L, 202L)), eq(CommentStatus.BLOCKED), any()))
                .thenReturn(List.of(
                        createDelta(10L, null, true, 1, 1),
                        createDelta(10L, 200L, false, 2, 2)));

        manageService.batchUpdateStatus(List.of(100L, 201L, 202L, 100L), CommentStatus.BLOCKED);

        InOrder order = inOrder(commentMapper, animeStatsMapper);
        order.verify(commentMapper).lockInvolvedRootsForUpdate(List.of(100L, 201L, 202L));
        order.verify(commentMapper).updateStatusReturningDeltas(
                eq(List.of(100L, 201L, 202L)), eq(CommentStatus.BLOCKED), any());
        order.verify(commentMapper).batchDecrementReplyCount(List.of(new CommentCountDelta(200L, 2)));
        order.verify(animeStatsMapper).batchDecrementCommentCount(
                eq(List.of(new AnimeCountDelta(10L, 1))), any(OffsetDateTime.class));
    }

    @Test
    void batchDeleteCommentsLocksRootsFirstAndOnlyDecrementsLiveRoots() {
        when(commentMapper.softDeleteReturningDeltas(eq(List.of(999L)), any())).thenReturn(List.of());
        assertThatThrownBy(() -> manageService.deleteComment(999L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.COMMENT_NOT_FOUND);

        // 主楼 100 级联删子回复（effectiveRootId=null），独立删主楼 200 下的 1 条正常子回复
        when(commentMapper.softDeleteReturningDeltas(eq(List.of(100L, 201L)), any()))
                .thenReturn(List.of(
                        createDelta(10L, null, true, 1, 1),
                        createDelta(10L, null, false, 3, 2),
                        createDelta(11L, 200L, false, 1, 1)));

        manageService.batchDeleteComments(List.of(100L, 201L));

        InOrder order = inOrder(commentMapper, animeStatsMapper);
        order.verify(commentMapper).lockInvolvedRootsForUpdate(List.of(100L, 201L));
        order.verify(commentMapper).softDeleteReturningDeltas(eq(List.of(100L, 201L)), any());
        order.verify(commentMapper).batchDecrementReplyCount(List.of(new CommentCountDelta(200L, 1)));
        order.verify(animeStatsMapper).batchDecrementCommentCount(
                eq(List.of(new AnimeCountDelta(10L, 1))), any(OffsetDateTime.class));
    }

    private CommentMutationDelta createDelta(
            Long animeId, Long effectiveRootId, boolean rootComment, int affectedCount, int normalCount) {
        CommentMutationDelta delta = new CommentMutationDelta();
        delta.setAnimeId(animeId);
        delta.setEffectiveRootId(effectiveRootId);
        delta.setRootComment(rootComment);
        delta.setAffectedCount(affectedCount);
        delta.setNormalCount(normalCount);
        return delta;
    }
}
