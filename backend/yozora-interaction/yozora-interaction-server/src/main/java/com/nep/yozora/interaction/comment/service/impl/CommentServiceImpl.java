package com.nep.yozora.interaction.comment.service.impl;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.nep.yozora.anime.api.client.AnimeInternalClient;
import com.nep.yozora.anime.api.client.EpisodeInternalClient;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.CreateCommentRequest;
import com.nep.yozora.interaction.comment.model.dto.CreateReplyRequest;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.comment.service.CommentService;
import com.nep.yozora.interaction.common.mq.InteractionEventPublisher;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.interaction.stats.mapper.AnimeStatsMapper;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CommentServiceImpl implements CommentService {

    private final CommentMapper commentMapper;
    private final ContentLikeMapper contentLikeMapper;
    private final AnimeStatsMapper animeStatsMapper;
    private final AnimeInternalClient animeInternalClient;
    private final EpisodeInternalClient episodeInternalClient;
    private final InternalSummarySupport internalSummarySupport;
    private final TransactionTemplate transactionTemplate;
    private final InteractionEventPublisher interactionEventPublisher;

    /**
     * 普通用户在番剧讨论区或分集评论区发表主楼评论
     *
     * @param userId  发表用户 ID
     * @param request 发表主楼请求参数
     * @return 新建主楼评论视图
     */
    @Override
    public CommentVO createComment(Long userId, CreateCommentRequest request) {
        // 事务外完成目标可用性校验与作者摘要查询，避免提交后外部 RPC 失败导致重复提交
        Long animeId = resolveAvailableAnimeId(request.targetType(), request.targetId());
        Map<Long, UserSummaryDTO> userMap = internalSummarySupport.batchGetUsers(List.of(userId));

        Comment comment = new Comment();
        comment.setAnimeId(animeId);
        comment.setTargetType(request.targetType());
        comment.setTargetId(request.targetId());
        comment.setUserId(userId);
        comment.setContent(request.content());
        comment.setReplyCount(0);
        comment.setLikeCount(0);
        comment.setStatus(CommentStatus.NORMAL);

        OffsetDateTime now = TimeUtils.utcNow();
        transactionTemplate.executeWithoutResult(status -> {
            commentMapper.insert(comment);
            animeStatsMapper.incrementCommentCount(animeId, 1, now);
            interactionEventPublisher.publishAnimeStatsChangedQuietly(animeId);
        });

        return CommentVO.of(comment, userMap.get(userId), false, userId, List.of());
    }

    /**
     * 普通用户回复指定正常评论（主楼或子回复）
     *
     * @param userId    回复用户 ID
     * @param commentId 被回复评论 ID
     * @param request   回复请求参数
     * @return 新建子回复视图
     */
    @Override
    public CommentReplyVO createReply(Long userId, Long commentId, CreateReplyRequest request) {
        Comment initialParent = commentMapper.selectById(commentId);
        if (initialParent == null || initialParent.getStatus() != CommentStatus.NORMAL) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }

        // 事务外校验目标上架可用并前置查询作者与被回复者摘要，避免落库后再因 Feign 失败报错
        resolveAvailableAnimeId(initialParent.getTargetType(), initialParent.getTargetId());
        Map<Long, UserSummaryDTO> userMap = internalSummarySupport.batchGetUsers(
                List.of(userId, initialParent.getUserId()));

        Long rootId = initialParent.isRoot() ? initialParent.getId() : initialParent.getRootId();
        List<Long> lockIds = rootId.equals(commentId) ? List.of(rootId) : List.of(rootId, commentId);

        // 本地短事务内按主键升序锁定主楼（及被回复子回复），防并发删主楼或计数漂移
        Comment reply = transactionTemplate.execute(status -> {
            Map<Long, Comment> locked = commentMapper.selectByIdsForUpdate(lockIds).stream()
                    .collect(Collectors.toMap(Comment::getId, Function.identity()));
            Comment root = locked.get(rootId);
            Comment parent = locked.get(commentId);
            if (root == null || root.getStatus() != CommentStatus.NORMAL
                    || parent == null || parent.getStatus() != CommentStatus.NORMAL) {
                throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
            }

            Comment created = new Comment();
            created.setAnimeId(root.getAnimeId());
            created.setTargetType(root.getTargetType());
            created.setTargetId(root.getTargetId());
            created.setRootId(root.getId());
            created.setParentId(parent.getId());
            created.setReplyToUserId(parent.getUserId());
            created.setUserId(userId);
            created.setContent(request.content());
            created.setReplyCount(0);
            created.setLikeCount(0);
            created.setStatus(CommentStatus.NORMAL);

            commentMapper.insert(created);
            commentMapper.incrementReplyCount(root.getId(), 1);
            return created;
        });

        return CommentReplyVO.of(
                reply, userMap.get(userId), userMap.get(reply.getReplyToUserId()), false, userId);
    }

    /**
     * 普通用户逻辑删除本人正常评论（删主楼时级联逻辑删除未删子回复）
     *
     * @param userId    当前普通用户 ID
     * @param commentId 评论 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOwnComment(Long userId, Long commentId) {
        Comment snapshot = commentMapper.selectById(commentId);
        if (snapshot == null || snapshot.getStatus() == CommentStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }
        if (!userId.equals(snapshot.getUserId())) {
            throw new BusinessException(ApiCode.FORBIDDEN, "无权删除他人发表的评论");
        }
        if (snapshot.getStatus() == CommentStatus.BLOCKED) {
            throw new BusinessException(InteractionApiCode.COMMENT_BLOCKED_RESTRICTED);
        }

        // 按主键升序锁定主楼与当前评论（rootId < childId），保证与发回复/管理端删除同向加锁防死锁
        List<Long> lockIds = snapshot.isRoot()
                ? List.of(commentId)
                : List.of(snapshot.getRootId(), commentId);
        Map<Long, Comment> locked = commentMapper.selectByIdsForUpdate(lockIds).stream()
                .collect(Collectors.toMap(Comment::getId, Function.identity()));
        Comment current = locked.get(commentId);
        if (current == null || current.getStatus() == CommentStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }
        if (current.getStatus() == CommentStatus.BLOCKED) {
            throw new BusinessException(InteractionApiCode.COMMENT_BLOCKED_RESTRICTED);
        }

        OffsetDateTime now = TimeUtils.utcNow();
        if (current.isRoot()) {
            commentMapper.softDeleteReturningDeltas(List.of(commentId), now);
            animeStatsMapper.decrementCommentCount(current.getAnimeId(), 1, now);
            interactionEventPublisher.publishAnimeStatsChangedQuietly(current.getAnimeId());
            return;
        }

        commentMapper.update(null, new LambdaUpdateWrapper<Comment>()
                .set(Comment::getStatus, CommentStatus.DELETED)
                .set(Comment::getUpdatedAt, now)
                .eq(Comment::getId, commentId));
        commentMapper.decrementReplyCount(current.getRootId(), 1);
    }

    /**
     * 普通用户幂等点赞指定可见评论
     *
     * @param userId    用户 ID
     * @param commentId 评论 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void likeComment(Long userId, Long commentId) {
        Comment comment = commentMapper.selectById(commentId);
        if (comment == null || comment.getStatus() == CommentStatus.DELETED) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }
        if (comment.getStatus() != CommentStatus.NORMAL) {
            throw new BusinessException(InteractionApiCode.COMMENT_LIKE_UNAVAILABLE);
        }
        if (!comment.isRoot()) {
            Comment root = commentMapper.selectById(comment.getRootId());
            if (root == null || root.getStatus() != CommentStatus.NORMAL) {
                throw new BusinessException(InteractionApiCode.COMMENT_LIKE_UNAVAILABLE);
            }
        }

        int inserted = contentLikeMapper.insertIgnore(userId, LikeTargetType.COMMENT, commentId, TimeUtils.utcNow());
        if (inserted > 0) {
            commentMapper.incrementLikeCount(commentId);
        }
    }

    /**
     * 普通用户幂等取消点赞指定评论
     *
     * @param userId    用户 ID
     * @param commentId 评论 ID
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlikeComment(Long userId, Long commentId) {
        int deleted = contentLikeMapper.deleteLike(userId, LikeTargetType.COMMENT, commentId);
        if (deleted > 0) {
            commentMapper.decrementLikeCount(commentId);
        }
    }

    private Long resolveAvailableAnimeId(CommentTargetType targetType, Long targetId) {
        if (targetType == CommentTargetType.ANIME) {
            ApiResponse<AnimeInternalSummaryDTO> response = animeInternalClient.getAnime(targetId);
            AnimeInternalSummaryDTO anime = response != null ? response.data() : null;
            if (anime == null || !anime.available()) {
                throw new BusinessException(InteractionApiCode.COMMENT_TARGET_UNAVAILABLE);
            }
            return targetId;
        }

        ApiResponse<EpisodeInternalSummaryDTO> response = episodeInternalClient.getEpisode(targetId);
        EpisodeInternalSummaryDTO episode = response != null ? response.data() : null;
        if (episode == null || !episode.available()) {
            throw new BusinessException(InteractionApiCode.COMMENT_TARGET_UNAVAILABLE);
        }
        return episode.animeId();
    }
}
