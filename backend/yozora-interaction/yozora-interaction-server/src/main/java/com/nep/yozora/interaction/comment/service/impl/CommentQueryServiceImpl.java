package com.nep.yozora.interaction.comment.service.impl;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.dto.EpisodeInternalSummaryDTO;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.common.mybatis.utils.PageUtils;
import com.nep.yozora.interaction.api.constants.InteractionApiCode;
import com.nep.yozora.interaction.comment.constants.CommentConstants;
import com.nep.yozora.interaction.comment.mapper.CommentMapper;
import com.nep.yozora.interaction.comment.model.dto.PublicCommentPageQuery;
import com.nep.yozora.interaction.comment.model.entity.Comment;
import com.nep.yozora.interaction.comment.model.enums.CommentStatus;
import com.nep.yozora.interaction.comment.model.enums.CommentTargetType;
import com.nep.yozora.interaction.comment.model.vo.CommentReplyVO;
import com.nep.yozora.interaction.comment.model.vo.CommentVO;
import com.nep.yozora.interaction.comment.model.vo.MyCommentItemVO;
import com.nep.yozora.interaction.comment.service.CommentQueryService;
import com.nep.yozora.interaction.common.support.InternalSummarySupport;
import com.nep.yozora.interaction.like.mapper.ContentLikeMapper;
import com.nep.yozora.interaction.like.model.enums.LikeTargetType;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CommentQueryServiceImpl implements CommentQueryService {

    private final CommentMapper commentMapper;
    private final ContentLikeMapper contentLikeMapper;
    private final InternalSummarySupport internalSummarySupport;

    /**
     * 公开分页查询指定目标的主楼评论列表（附带每条主楼前 3 条预览子回复）
     *
     * @param query         目标、排序与分页参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 主楼评论分页结果
     */
    @Override
    public PageResult<CommentVO> pageRootComments(PublicCommentPageQuery query, Long currentUserId) {
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<Comment>()
                .eq(Comment::getTargetType, query.getTargetType())
                .eq(Comment::getTargetId, query.getTargetId())
                .isNull(Comment::getRootId)
                .eq(Comment::getStatus, CommentStatus.NORMAL);

        switch (query.resolveSort()) {
            case HOT -> wrapper.orderByDesc(Comment::getLikeCount)
                    .orderByDesc(Comment::getCreatedAt)
                    .orderByDesc(Comment::getId);
            case LATEST -> wrapper.orderByDesc(Comment::getCreatedAt)
                    .orderByDesc(Comment::getId);
        }

        IPage<Comment> page = commentMapper.selectPage(PageUtils.toPage(query), wrapper);
        List<Comment> roots = page.getRecords();
        if (roots == null || roots.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        // 单次窗口函数查询当前页所有有回复主楼的前 3 条预览子回复
        List<Long> rootIdsWithReplies = roots.stream()
                .filter(item -> item.getReplyCount() != null && item.getReplyCount() > 0)
                .map(Comment::getId)
                .toList();
        List<Comment> previewReplies = rootIdsWithReplies.isEmpty()
                ? List.of()
                : commentMapper.selectPreviewRepliesByRootIds(rootIdsWithReplies, CommentConstants.PREVIEW_REPLY_LIMIT);

        // 合并主楼与预览回复的用户 ID 与评论 ID，一次性批量回填作者摘要与点赞态
        List<Long> userIds = new ArrayList<>(roots.size() + previewReplies.size() * 2);
        List<Long> allCommentIds = new ArrayList<>(roots.size() + previewReplies.size());
        for (Comment root : roots) {
            userIds.add(root.getUserId());
            allCommentIds.add(root.getId());
        }
        for (Comment reply : previewReplies) {
            userIds.add(reply.getUserId());
            if (reply.getReplyToUserId() != null) {
                userIds.add(reply.getReplyToUserId());
            }
            allCommentIds.add(reply.getId());
        }

        Map<Long, UserSummaryDTO> userMap = internalSummarySupport.batchGetUsers(userIds);
        Set<Long> likedIds = currentUserId == null
                ? Set.of()
                : new HashSet<>(contentLikeMapper.selectLikedTargetIds(
                        currentUserId, LikeTargetType.COMMENT, allCommentIds));

        Map<Long, List<CommentReplyVO>> previewMap = previewReplies.stream()
                .collect(Collectors.groupingBy(
                        Comment::getRootId,
                        Collectors.mapping(
                                reply -> CommentReplyVO.of(
                                        reply,
                                        userMap.get(reply.getUserId()),
                                        userMap.get(reply.getReplyToUserId()),
                                        likedIds.contains(reply.getId()),
                                        currentUserId),
                                Collectors.toList())));

        return PageUtils.of(page, root -> CommentVO.of(
                root,
                userMap.get(root.getUserId()),
                likedIds.contains(root.getId()),
                currentUserId,
                previewMap.getOrDefault(root.getId(), List.of())));
    }

    /**
     * 公开按时间正序分页查询指定正常主楼下的全部子回复
     *
     * @param rootId        主楼评论 ID
     * @param query         分页参数
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 子回复分页结果
     */
    @Override
    public PageResult<CommentReplyVO> pageReplies(Long rootId, PageQuery query, Long currentUserId) {
        Comment root = commentMapper.selectById(rootId);
        if (root == null || !root.isRoot() || root.getStatus() != CommentStatus.NORMAL) {
            throw new BusinessException(InteractionApiCode.COMMENT_NOT_FOUND);
        }

        IPage<Comment> page = commentMapper.selectPage(
                PageUtils.toPage(query),
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getRootId, rootId)
                        .eq(Comment::getStatus, CommentStatus.NORMAL)
                        .orderByAsc(Comment::getCreatedAt)
                        .orderByAsc(Comment::getId));

        List<Comment> replies = page.getRecords();
        if (replies == null || replies.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> userIds = new ArrayList<>(replies.size() * 2);
        List<Long> replyIds = new ArrayList<>(replies.size());
        for (Comment reply : replies) {
            userIds.add(reply.getUserId());
            if (reply.getReplyToUserId() != null) {
                userIds.add(reply.getReplyToUserId());
            }
            replyIds.add(reply.getId());
        }

        Map<Long, UserSummaryDTO> userMap = internalSummarySupport.batchGetUsers(userIds);
        Set<Long> likedIds = currentUserId == null
                ? Set.of()
                : new HashSet<>(contentLikeMapper.selectLikedTargetIds(
                        currentUserId, LikeTargetType.COMMENT, replyIds));

        return PageUtils.of(page, reply -> CommentReplyVO.of(
                reply,
                userMap.get(reply.getUserId()),
                userMap.get(reply.getReplyToUserId()),
                likedIds.contains(reply.getId()),
                currentUserId));
    }

    /**
     * 普通用户分页查看本人全部未删除评论（含主楼、子回复与已屏蔽记录）
     *
     * @param userId 用户 ID
     * @param query  分页参数
     * @return 我的评论分页结果
     */
    @Override
    public PageResult<MyCommentItemVO> pageMyComments(Long userId, PageQuery query) {
        IPage<Comment> page = commentMapper.selectPage(
                PageUtils.toPage(query),
                new LambdaQueryWrapper<Comment>()
                        .eq(Comment::getUserId, userId)
                        .ne(Comment::getStatus, CommentStatus.DELETED)
                        .orderByDesc(Comment::getCreatedAt)
                        .orderByDesc(Comment::getId));

        List<Comment> records = page.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageResult<>(List.of(), page.getTotal(), page.getCurrent(), page.getSize());
        }

        List<Long> animeIds = records.stream().map(Comment::getAnimeId).toList();
        List<Long> episodeIds = records.stream()
                .filter(item -> item.getTargetType() == CommentTargetType.EPISODE)
                .map(Comment::getTargetId)
                .toList();

        Map<Long, AnimeInternalSummaryDTO> animeMap = internalSummarySupport.batchGetAnimes(animeIds);
        Map<Long, EpisodeInternalSummaryDTO> episodeMap = internalSummarySupport.batchGetEpisodes(episodeIds);

        return PageUtils.of(page, item -> MyCommentItemVO.of(
                item,
                animeMap.get(item.getAnimeId()),
                item.getTargetType() == CommentTargetType.EPISODE ? episodeMap.get(item.getTargetId()) : null));
    }
}
