package com.nep.yozora.interaction.comment.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.CreateCommentRequest;
import com.nep.yozora.interaction.comment.model.dto.CreateReplyRequest;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class CommentServiceImplTest {

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private ContentLikeMapper contentLikeMapper;

    @Mock
    private AnimeStatsMapper animeStatsMapper;

    @Mock
    private AnimeInternalClient animeInternalClient;

    @Mock
    private EpisodeInternalClient episodeInternalClient;

    @Mock
    private InternalSummarySupport internalSummarySupport;

    @Mock
    private TransactionTemplate transactionTemplate;

    @Mock
    private InteractionEventPublisher interactionEventPublisher;

    private CommentServiceImpl commentService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Comment.class);
    }

    @BeforeEach
    void setUp() {
        commentService = new CommentServiceImpl(
                commentMapper,
                contentLikeMapper,
                animeStatsMapper,
                animeInternalClient,
                episodeInternalClient,
                internalSummarySupport,
                transactionTemplate,
                interactionEventPublisher);
    }

    @Test
    void createEpisodeCommentPersistsAuthoritativeAnimeIdAndIncrementsStats() {
        when(episodeInternalClient.getEpisode(20L)).thenReturn(ApiResponse.success(
                EpisodeInternalSummaryDTO.builder().id(20L).animeId(10L).available(true).build()));
        doAnswer(invocation -> {
            Consumer<TransactionStatus> callback = invocation.getArgument(0);
            callback.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
        when(commentMapper.insert(any(Comment.class))).thenAnswer(invocation -> {
            Comment target = invocation.getArgument(0);
            target.setId(500L);
            target.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
            return 1;
        });
        when(internalSummarySupport.batchGetUsers(List.of(1001L))).thenReturn(Map.of(
                1001L, UserSummaryDTO.builder().id(1001L).nickname("夜空旅人").build()));

        CommentVO result = commentService.createComment(
                1001L, new CreateCommentRequest(CommentTargetType.EPISODE, 20L, "这一集太刀了"));

        assertThat(result.id()).isEqualTo("500");
        assertThat(result.animeId()).isEqualTo("10");
        assertThat(result.authorNickname()).isEqualTo("夜空旅人");
        InOrder order = inOrder(internalSummarySupport, transactionTemplate);
        order.verify(internalSummarySupport).batchGetUsers(List.of(1001L));
        order.verify(transactionTemplate).executeWithoutResult(any());
        verify(animeStatsMapper).incrementCommentCount(eq(10L), eq(1), any(OffsetDateTime.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createReplyToChildLocksRootAndParentAndIncrementsRootReplyCount() {
        Comment root = createComment(100L, null, null, null, 1001L, CommentStatus.NORMAL);
        Comment parent = createComment(101L, 100L, 100L, 1001L, 1002L, CommentStatus.NORMAL);
        when(commentMapper.selectById(101L)).thenReturn(parent);
        when(animeInternalClient.getAnime(10L)).thenReturn(ApiResponse.success(
                AnimeInternalSummaryDTO.builder().id(10L).available(true).build()));
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<Comment> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
        when(commentMapper.selectByIdsForUpdate(List.of(100L, 101L))).thenReturn(List.of(root, parent));
        when(commentMapper.insert(any(Comment.class))).thenAnswer(invocation -> {
            Comment target = invocation.getArgument(0);
            target.setId(102L);
            target.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:05:00Z"));
            return 1;
        });
        when(internalSummarySupport.batchGetUsers(List.of(1003L, 1002L))).thenReturn(Map.of(
                1003L, UserSummaryDTO.builder().id(1003L).nickname("三楼").build(),
                1002L, UserSummaryDTO.builder().id(1002L).nickname("二楼").build()));

        CommentReplyVO result = commentService.createReply(1003L, 101L, new CreateReplyRequest("赞同二楼"));

        assertThat(result.id()).isEqualTo("102");
        assertThat(result.rootId()).isEqualTo("100");
        assertThat(result.parentId()).isEqualTo("101");
        assertThat(result.replyToNickname()).isEqualTo("二楼");
        InOrder order = inOrder(internalSummarySupport, transactionTemplate);
        order.verify(internalSummarySupport).batchGetUsers(List.of(1003L, 1002L));
        order.verify(transactionTemplate).execute(any());
        verify(commentMapper).incrementReplyCount(100L, 1);
    }

    @Test
    void deleteOwnRootAndChildFollowLockOrderAndUpdateCounts() {
        // 删除主楼：级联逻辑删除子回复并扣减 anime_stats.comment_count
        Comment root = createComment(100L, null, null, null, 1001L, CommentStatus.NORMAL);
        when(commentMapper.selectById(100L)).thenReturn(root);
        when(commentMapper.selectByIdsForUpdate(List.of(100L))).thenReturn(List.of(root));
        commentService.deleteOwnComment(1001L, 100L);
        verify(commentMapper).softDeleteReturningDeltas(eq(List.of(100L)), any(OffsetDateTime.class));
        verify(animeStatsMapper).decrementCommentCount(eq(10L), eq(1), any(OffsetDateTime.class));

        // 删除子回复：按 [rootId, childId] 顺序加锁，扣减主楼 reply_count
        Comment child = createComment(101L, 100L, 100L, 1001L, 1002L, CommentStatus.NORMAL);
        when(commentMapper.selectById(101L)).thenReturn(child);
        when(commentMapper.selectByIdsForUpdate(List.of(100L, 101L))).thenReturn(List.of(root, child));
        commentService.deleteOwnComment(1002L, 101L);
        verify(commentMapper).update(isNull(), any());
        verify(commentMapper).decrementReplyCount(100L, 1);
    }

    @Test
    void likeCommentRejectsChildUnderBlockedRootAndEnforcesIdempotency() {
        Comment blockedRoot = createComment(100L, null, null, null, 1001L, CommentStatus.BLOCKED);
        Comment child = createComment(101L, 100L, 100L, 1001L, 1002L, CommentStatus.NORMAL);
        when(commentMapper.selectById(101L)).thenReturn(child);
        when(commentMapper.selectById(100L)).thenReturn(blockedRoot);

        assertThatThrownBy(() -> commentService.likeComment(1003L, 101L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.COMMENT_LIKE_UNAVAILABLE);
        verify(commentMapper, never()).incrementLikeCount(101L);

        Comment normalRoot = createComment(200L, null, null, null, 1001L, CommentStatus.NORMAL);
        when(commentMapper.selectById(200L)).thenReturn(normalRoot);
        when(contentLikeMapper.insertIgnore(eq(1003L), eq(LikeTargetType.COMMENT), eq(200L), any()))
                .thenReturn(1, 0);
        commentService.likeComment(1003L, 200L);
        commentService.likeComment(1003L, 200L);
        verify(commentMapper).incrementLikeCount(200L);
    }

    private Comment createComment(
            Long id, Long rootId, Long parentId, Long replyToUserId, Long userId, CommentStatus status) {
        Comment comment = new Comment();
        comment.setId(id);
        comment.setAnimeId(10L);
        comment.setTargetType(CommentTargetType.ANIME);
        comment.setTargetId(10L);
        comment.setRootId(rootId);
        comment.setParentId(parentId);
        comment.setReplyToUserId(replyToUserId);
        comment.setUserId(userId);
        comment.setContent("测试内容");
        comment.setReplyCount(0);
        comment.setLikeCount(0);
        comment.setStatus(status);
        comment.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        return comment;
    }
}
