import type { EpisodeType } from "../anime/episode";
import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const COMMENT_TARGET_TYPES = ["ANIME", "EPISODE"] as const;
export type CommentTargetType = (typeof COMMENT_TARGET_TYPES)[number];

export const COMMENT_TARGET_TYPE_LABELS: Record<CommentTargetType, string> = {
  ANIME: "番剧讨论区",
  EPISODE: "分集评论区",
};

export const COMMENT_STATUSES = ["NORMAL", "BLOCKED", "DELETED"] as const;
export type CommentStatus = (typeof COMMENT_STATUSES)[number];

export const MODERABLE_COMMENT_STATUSES = ["NORMAL", "BLOCKED"] as const;
export type ModerableCommentStatus =
  (typeof MODERABLE_COMMENT_STATUSES)[number];

export const COMMENT_STATUS_LABELS: Record<CommentStatus, string> = {
  NORMAL: "正常",
  BLOCKED: "已屏蔽",
  DELETED: "已删除",
};

export interface AdminCommentItem {
  id: string;
  animeId: string;
  animeTitle: string | null;
  targetType: CommentTargetType;
  targetId: string;
  episodeType: EpisodeType | null;
  episodeNumber: string | null;
  episodeTitle: string | null;
  rootId: string | null;
  parentId: string | null;
  userId: string;
  username: string | null;
  nickname: string | null;
  replyToUserId: string | null;
  replyToNickname: string | null;
  content: string;
  replyCount: number;
  likeCount: number;
  status: ModerableCommentStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminCommentPageQuery extends PageParams {
  animeId?: string;
  targetType?: CommentTargetType;
  targetId?: string;
  rootId?: string;
  userId?: string;
  status?: ModerableCommentStatus;
  keyword?: string;
  createdFrom?: string;
  createdTo?: string;
}

/** 创建管理端评论治理接口客户端 */
export function createAdminCommentApi(http: HttpClient) {
  return {
    pageComments(query: AdminCommentPageQuery = {}) {
      const keyword = query.keyword?.trim();
      return http.get<PageResult<AdminCommentItem>>("/admin/comments", {
        params: {
          page: query.page,
          size: query.size,
          animeId: query.animeId || undefined,
          targetType: query.targetType || undefined,
          targetId: query.targetId || undefined,
          rootId: query.rootId || undefined,
          userId: query.userId || undefined,
          status: query.status || undefined,
          keyword: keyword || undefined,
          createdFrom: query.createdFrom || undefined,
          createdTo: query.createdTo || undefined,
        },
      });
    },

    updateStatus(commentId: string, status: ModerableCommentStatus) {
      return http.put<void>(`/admin/comments/${commentId}/status`, { status });
    },

    batchUpdateStatus(commentIds: string[], status: ModerableCommentStatus) {
      return http.put<void>("/admin/comments/batch-status", {
        commentIds,
        status,
      });
    },

    deleteComment(commentId: string) {
      return http.delete<void>(`/admin/comments/${commentId}`);
    },

    batchDeleteComments(commentIds: string[]) {
      return http.post<void>("/admin/comments/batch-delete", { commentIds });
    },
  };
}
