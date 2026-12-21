package com.nep.yozora.interaction.comment.service.impl;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.core.utils.SqlUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.CommentCountDelta;
import com.nep.yozora.interaction.comment.model.dto.CommentMutationDelta;
import com.nep.yozora.interaction.comment.model.dto.CommentPageQuery;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentManageItemVO;
import com.nep.yozora.interaction.comment.service.CommentManageService;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.interaction.stats.model.dto.AnimeCountDelta;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CommentManageServiceImpl implements CommentManageService {

    private final CommentMapper commentMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final InternalSummarySupport internalSummarySupport;
    private final InteractionEventPublisher interactionEventPublisher;

    /**
     * 多维度分页检索未逻辑删除的评论列表
     *
     * @param query 检索与分页参数
     * @return 评论治理分页结果
     */
    @Override
    public PageResult<CommentManageItemVO> pageComments(CommentPageQuery query) {
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<Comment>()
                .ne(Comment::getStatus, CommentStatus.DELETED)
                .eq(query.getAnimeId() != null, Comment::getAnimeId, query.getAnimeId())
                .eq(query.getTargetType() != null, Comment::getTargetType, query.getTargetType())
                .eq(query.getTargetId() != null, Comment::getTargetId, query.getTargetId())
                .eq(query.getRootId() != null, Comment::getRootId, query.getRootId())
                .eq(query.getUserId() != null, Comment::getUserId, query.getUserId())
                .eq(query.getStatus() != null, Comment::getStatus, query.getStatus())
                .ge(query.getCreatedFrom() != null, Comment::getCreatedAt, query.getCreatedFrom())
                .le(query.getCreatedTo() != null, Comment::getCreatedAt, query.getCreatedTo())
                .orderByDesc(Comment::getCreatedAt)
                .orderByDesc(Comment::getId);

        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.apply(SqlUtils.likeSql("content"), SqlUtils.toContainsLikePattern(query.getKeyword()));
        }

        IPage<Comment> page = commentMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<Comment> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> animeIds = records.stream().map(Comment::getAnimeId).toList();
        List<Long> episodeIds = records.stream()
                .filter(item -> item.getTargetType() == CommentTargetType.EPISODE)
                .map(Comment::getTargetId)
                .toList();
        List<Long> userIds = new ArrayList<>(records.size() * 2);
        for (Comment item : records) {
            userIds.add(item.getUserId());
            if (item.getReplyToUserId() != null) {
                userIds.add(item.getReplyToUserId());
            }
        }

        Map<Long, AnimeInternalSummaryDTO> animeMap = internalSummarySupport.batchGetAnimes(animeIds);
        Map<Long, EpisodeInternalSummaryDTO> episodeMap = internalSummarySupport.batchGetEpisodes(episodeIds);
        Map<Long, UserSummaryDTO> userMap = internalSummarySupport.batchGetUsers(userIds);

        return PageUtils.of(page, item -> CommentManageItemVO.of(
                item,
                animeMap.get(item.getAnimeId()),
                item.getTargetType() == CommentTargetType.EPISODE ? episodeMap.get(item.getTargetId()) : null,
                userMap.get(item.getUserId()),
                item.getReplyToUserId() != null ? userMap.get(item.getReplyToUserId()) : null));
    }

    /**
     * 更新单条未逻辑删除评论的治理状态（NORMAL / BLOCKED）
     *
     * @param commentId    评论 ID
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long commentId, CommentStatus targetStatus) {
        // 先锁定所属主楼，确保与用户端发回复/删子回复保持主楼优先的统一锁序
        commentMapper.lockInvolvedRootsForUpdate(List.of(commentId));

        Comment existing = commentMapper.selectById(commentId);
        if (existing == null || existing.getStatus() == CommentStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }
        if (existing.getStatus() == targetStatus) {
            return;
        }

        OffsetDateTime now = TimeUtils.utcNow();
        List<CommentMutationDelta> deltas = commentMapper.updateStatusReturningDeltas(
                List.of(commentId), targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 批量更新未逻辑删除评论的治理状态（NORMAL / BLOCKED）
     *
     * @param commentIds   评论 ID 列表
     * @param targetStatus 目标状态
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchUpdateStatus(List<Long> commentIds, CommentStatus targetStatus) {
        List<Long> distinctIds = commentIds.stream().distinct().toList();
        // 先批量按主键升序锁定所有涉及主楼，避免与并发回复形成反向加锁死锁
        commentMapper.lockInvolvedRootsForUpdate(distinctIds);

        OffsetDateTime now = TimeUtils.utcNow();
        List<CommentMutationDelta> deltas = commentMapper.updateStatusReturningDeltas(distinctIds, targetStatus, now);
        syncStatsForStatusChange(deltas, targetStatus, now);
    }

    /**
     * 逻辑删除单条未删除评论（删主楼时级联删除未删子回复）
     *
     * @param commentId 评论 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(Long commentId) {
        // 独立语句先锁定涉及主楼，确保后续级联删除以新语句快照看到已提交的新回复
        commentMapper.lockInvolvedRootsForUpdate(List.of(commentId));

        OffsetDateTime now = TimeUtils.utcNow();
        List<CommentMutationDelta> deltas = commentMapper.softDeleteReturningDeltas(List.of(commentId), now);
        if (deltas.isEmpty()) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }
        syncStatsForDeletion(deltas, now);
    }

    /**
     * 批量逻辑删除未删除评论（删主楼时级联删除未删子回复）
     *
     * @param commentIds 评论 ID 列表
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDeleteComments(List<Long> commentIds) {
        List<Long> distinctIds = commentIds.stream().distinct().toList();
        // 独立语句先批量锁定涉及主楼，保证统一主楼优先锁序及级联删除新快照可见性
        commentMapper.lockInvolvedRootsForUpdate(distinctIds);

        OffsetDateTime now = TimeUtils.utcNow();
        List<CommentMutationDelta> deltas = commentMapper.softDeleteReturningDeltas(distinctIds, now);
        syncStatsForDeletion(deltas, now);
    }

    private void syncStatsForStatusChange(
            List<CommentMutationDelta> deltas, CommentStatus targetStatus, OffsetDateTime now) {
        List<CommentCountDelta> replyDeltas = deltas.stream()
                .filter(delta -> Boolean.FALSE.equals(delta.getRootComment())
                        && delta.getEffectiveRootId() != null
                        && delta.getAffectedCount() != null
                        && delta.getAffectedCount() > 0)
                .map(delta -> new CommentCountDelta(delta.getEffectiveRootId(), delta.getAffectedCount()))
                .toList();
        List<AnimeCountDelta> rootDeltas = deltas.stream()
                .filter(delta -> Boolean.TRUE.equals(delta.getRootComment())
                        && delta.getAffectedCount() != null
                        && delta.getAffectedCount() > 0)
                .map(delta -> new AnimeCountDelta(delta.getAnimeId(), delta.getAffectedCount()))
                .toList();

        // 按 comments -> anime_stats 统一锁序批量更新计数
        if (!replyDeltas.isEmpty()) {
            if (targetStatus == CommentStatus.NORMAL) {
                commentMapper.batchIncrementReplyCount(replyDeltas);
            } else {
                commentMapper.batchDecrementReplyCount(replyDeltas);
            }
        }
        if (!rootDeltas.isEmpty()) {
            if (targetStatus == CommentStatus.NORMAL) {
                animeStatsMapper.batchIncrementCommentCount(rootDeltas, now);
            } else {
                animeStatsMapper.batchDecrementCommentCount(rootDeltas, now);
            }
            interactionEventPublisher.publishAnimeStatsChangedQuietly(
                    rootDeltas.stream().map(AnimeCountDelta::animeId).toList());
        }
    }

    private void syncStatsForDeletion(List<CommentMutationDelta> deltas, OffsetDateTime now) {
        List<CommentCountDelta> replyDeltas = deltas.stream()
                .filter(delta -> Boolean.FALSE.equals(delta.getRootComment())
                        && delta.getEffectiveRootId() != null
                        && delta.getNormalCount() != null
                        && delta.getNormalCount() > 0)
                .map(delta -> new CommentCountDelta(delta.getEffectiveRootId(), delta.getNormalCount()))
                .toList();
        List<AnimeCountDelta> rootDeltas = deltas.stream()
                .filter(delta -> Boolean.TRUE.equals(delta.getRootComment())
                        && delta.getNormalCount() != null
                        && delta.getNormalCount() > 0)
                .map(delta -> new AnimeCountDelta(delta.getAnimeId(), delta.getNormalCount()))
                .toList();

        if (!replyDeltas.isEmpty()) {
            commentMapper.batchDecrementReplyCount(replyDeltas);
        }
        if (!rootDeltas.isEmpty()) {
            animeStatsMapper.batchDecrementCommentCount(rootDeltas, now);
            interactionEventPublisher.publishAnimeStatsChangedQuietly(
                    rootDeltas.stream().map(AnimeCountDelta::animeId).toList());
        }
    }
}
