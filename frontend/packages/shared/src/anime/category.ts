import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";

export const ENABLE_STATUSES = ["ENABLED", "DISABLED"] as const;
export type EnableStatus = (typeof ENABLE_STATUSES)[number];

export const ENABLE_STATUS_LABELS: Record<EnableStatus, string> = {
  ENABLED: "启用",
  DISABLED: "停用",
};

export interface PublicCategory {
  id: string;
  code: string;
  name: string;
  sortOrder: number;
}

export interface AdminCategory extends PublicCategory {
  status: EnableStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminCategoryPageQuery extends PageParams {
  status?: EnableStatus;
  keyword?: string;
}

export interface CategoryUpsertParams {
  code: string;
  name: string;
  sortOrder?: number;
}

/** 创建 C 端公开番剧分类查询客户端 */
export function createWebCategoryApi(client: HttpClient) {
  return {
    listCategories(): Promise<PublicCategory[]> {
      return client.get<PublicCategory[]>("/categories");
    },
  };
}

/** 创建管理端番剧分类分页、维护与批量治理客户端 */
export function createAdminCategoryApi(client: HttpClient) {
  return {
    pageCategories(
      query: AdminCategoryPageQuery,
    ): Promise<PageResult<AdminCategory>> {
      return client.get<PageResult<AdminCategory>>("/admin/categories", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          ...(query.status ? { status: query.status } : {}),
          ...(query.keyword?.trim() ? { keyword: query.keyword.trim() } : {}),
        },
      });
    },
    createCategory(params: CategoryUpsertParams): Promise<string> {
      return client.post<string>("/admin/categories", params);
    },
    updateCategory(
      categoryId: string,
      params: CategoryUpsertParams,
    ): Promise<void> {
      return client.put<void>(`/admin/categories/${categoryId}`, params);
    },
    updateCategoryStatus(
      categoryId: string,
      status: EnableStatus,
    ): Promise<void> {
      return client.put<void>(`/admin/categories/${categoryId}/status`, {
        status,
      });
    },
    batchUpdateCategoryStatus(
      categoryIds: string[],
      status: EnableStatus,
    ): Promise<void> {
      return client.put<void>("/admin/categories/batch-status", {
        categoryIds,
        status,
      });
    },
    deleteCategory(categoryId: string): Promise<void> {
      return client.delete<void>(`/admin/categories/${categoryId}`);
    },
    batchDeleteCategories(categoryIds: string[]): Promise<void> {
      return client.post<void>("/admin/categories/batch-delete", {
        categoryIds,
      });
    },
  };
}
