package com.nep.yozora.interaction.comment.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.PublicCommentPageQuery;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

@ExtendWith(MockitoExtension.class)
class CommentQueryServiceImplTest {

    @Mock
    private CommentMapper commentMapper;

    @Mock
    private ContentLikeMapper contentLikeMapper;

    @Mock
    private InternalSummarySupport internalSummarySupport;

    private CommentQueryServiceImpl queryService;

    @BeforeEach
    void setUp() {
        queryService = new CommentQueryServiceImpl(commentMapper, contentLikeMapper, internalSummarySupport);
    }

    @Test
    void pageRootCommentsAttachesPreviewRepliesUsersAndLikedFlags() {
        Comment root = createComment(100L, null, null, null, 1001L, 1, CommentStatus.NORMAL);
        Comment childReplyToRoot = createComment(101L, 100L, 100L, 1001L, 1002L, 0, CommentStatus.NORMAL);
        Comment childReplyToChild = createComment(102L, 100L, 101L, 1002L, 1003L, 0, CommentStatus.NORMAL);

        Page<Comment> dbPage = new Page<>(1, 20, 1);
        dbPage.setRecords(List.of(root));
        when(commentMapper.selectPage(any(), any())).thenReturn(dbPage);
        when(commentMapper.selectPreviewRepliesByRootIds(List.of(100L), CommentConstants.PREVIEW_REPLY_LIMIT))
                .thenReturn(List.of(childReplyToRoot, childReplyToChild));
        when(internalSummarySupport.batchGetUsers(any())).thenReturn(Map.of(
                1001L, UserSummaryDTO.builder().id(1001L).nickname("楼主").build(),
                1002L, UserSummaryDTO.builder().id(1002L).nickname("二楼").build(),
                1003L, UserSummaryDTO.builder().id(1003L).nickname("三楼").build()));
        when(contentLikeMapper.selectLikedTargetIds(eq(1001L), eq(LikeTargetType.COMMENT), any()))
                .thenReturn(List.of(100L, 102L));

        PublicCommentPageQuery query = new PublicCommentPageQuery();
        query.setTargetType(CommentTargetType.ANIME);
        query.setTargetId(10L);

        PageResult<CommentVO> result = queryService.pageRootComments(query, 1001L);

        assertThat(result.items()).hasSize(1);
        CommentVO vo = result.items().getFirst();
        assertThat(vo.liked()).isTrue();
        assertThat(vo.mine()).isTrue();
        assertThat(vo.previewReplies()).hasSize(2);
        // 直接回复主楼不展示 replyToNickname，回复子回复才展示被回复者昵称
        assertThat(vo.previewReplies().get(0).replyToNickname()).isNull();
        assertThat(vo.previewReplies().get(1).replyToNickname()).isEqualTo("二楼");
        assertThat(vo.previewReplies()).extracting(CommentReplyVO::liked).containsExactly(false, true);
    }

    @Test
    void pageRepliesRejectsBlockedOrNonRootComment() {
        Comment blockedRoot = createComment(100L, null, null, null, 1001L, 2, CommentStatus.BLOCKED);
        when(commentMapper.selectById(100L)).thenReturn(blockedRoot);

        assertThatThrownBy(() -> queryService.pageReplies(100L, new PageQuery(), null))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getApiCode())
                .isEqualTo(InteractionApiCode.COMMENT_NOT_FOUND);
    }

    private Comment createComment(
            Long id, Long rootId, Long parentId, Long replyToUserId, Long userId, int replyCount, CommentStatus status) {
        Comment comment = new Comment();
        comment.setId(id);
        comment.setAnimeId(10L);
        comment.setTargetType(CommentTargetType.ANIME);
        comment.setTargetId(10L);
        comment.setRootId(rootId);
        comment.setParentId(parentId);
        comment.setReplyToUserId(replyToUserId);
        comment.setUserId(userId);
        comment.setContent("测试评论");
        comment.setReplyCount(replyCount);
        comment.setLikeCount(0);
        comment.setStatus(status);
        comment.setCreatedAt(OffsetDateTime.parse("2026-12-20T06:00:00Z"));
        return comment;
    }
}
