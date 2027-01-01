import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const REVIEW_STATUSES = ["NORMAL", "BLOCKED", "DELETED"] as const;
export type ReviewStatus = (typeof REVIEW_STATUSES)[number];

export const MODERABLE_REVIEW_STATUSES = ["NORMAL", "BLOCKED"] as const;
export type ModerableReviewStatus = (typeof MODERABLE_REVIEW_STATUSES)[number];

export const REVIEW_STATUS_LABELS: Record<ReviewStatus, string> = {
  NORMAL: "正常",
  BLOCKED: "已屏蔽",
  DELETED: "已删除",
};

export interface AdminReviewItem {
  id: string;
  animeId: string;
  animeTitle: string | null;
  userId: string;
  username: string | null;
  nickname: string | null;
  score: number;
  content: string | null;
  likeCount: number;
  status: ModerableReviewStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminReviewPageQuery extends PageParams {
  animeId?: string;
  userId?: string;
  status?: ModerableReviewStatus;
  hasContent?: boolean;
  keyword?: string;
  createdFrom?: string;
  createdTo?: string;
}

/** 创建管理端评价治理接口客户端 */
export function createAdminReviewApi(http: HttpClient) {
  return {
    pageReviews(query: AdminReviewPageQuery = {}) {
      const keyword = query.keyword?.trim();
      return http.get<PageResult<AdminReviewItem>>("/admin/reviews", {
        params: {
          page: query.page,
          size: query.size,
          animeId: query.animeId || undefined,
          userId: query.userId || undefined,
          status: query.status || undefined,
          hasContent: query.hasContent,
          keyword: keyword || undefined,
          createdFrom: query.createdFrom || undefined,
          createdTo: query.createdTo || undefined,
        },
      });
    },

    updateStatus(reviewId: string, status: ModerableReviewStatus) {
      return http.put<void>(`/admin/reviews/${reviewId}/status`, { status });
    },

    batchUpdateStatus(reviewIds: string[], status: ModerableReviewStatus) {
      return http.put<void>("/admin/reviews/batch-status", {
        reviewIds,
        status,
      });
    },

    deleteReview(reviewId: string) {
      return http.delete<void>(`/admin/reviews/${reviewId}`);
    },

    batchDeleteReviews(reviewIds: string[]) {
      return http.post<void>("/admin/reviews/batch-delete", { reviewIds });
    },
  };
}
