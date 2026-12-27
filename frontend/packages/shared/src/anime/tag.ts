import type { HttpClient } from "../core/http";
import type { PageParams, PageResult } from "../core/protocol";
import type { EnableStatus } from "./category";

export const TAG_BATCH_CREATE_LIMIT = 100;
export const TAG_NAME_MAX_LENGTH = 32;

export interface PublicTag {
  id: string;
  name: string;
  featured: boolean;
  sortOrder: number;
}

export interface AdminTag extends PublicTag {
  status: EnableStatus;
  createdAt: string;
  updatedAt: string;
}

export interface AdminTagPageQuery extends PageParams {
  status?: EnableStatus;
  featured?: boolean;
  keyword?: string;
}

export interface TagUpsertParams {
  name: string;
  featured?: boolean;
  sortOrder?: number;
}

export interface BatchCreateTagsResult {
  createdCount: number;
  skippedNames: string[];
}

export interface ParsedBatchTagNames {
  names: string[];
  duplicateCount: number;
  tooLongNames: string[];
}

/** 解析批量新增标签文本（支持换行与中英文逗号分隔，按大小写不敏感去重并检查长度上限） */
export function parseBatchTagNames(raw: string): ParsedBatchTagNames {
  const tokens = raw
    .split(/[\r\n,，]+/)
    .map((item) => item.trim())
    .filter((item) => item.length > 0);

  const seen = new Set<string>();
  const names: string[] = [];
  const tooLongNames: string[] = [];
  let duplicateCount = 0;

  for (const token of tokens) {
    const key = token.toLowerCase();
    if (seen.has(key)) {
      duplicateCount += 1;
      continue;
    }
    seen.add(key);
    names.push(token);
    if (token.length > TAG_NAME_MAX_LENGTH) {
      tooLongNames.push(token);
    }
  }

  return { names, duplicateCount, tooLongNames };
}

/** 创建 C 端公开番剧标签查询客户端 */
export function createWebTagApi(client: HttpClient) {
  return {
    listTags(featured?: boolean): Promise<PublicTag[]> {
      return client.get<PublicTag[]>("/tags", {
        params: featured === undefined ? undefined : { featured },
      });
    },
  };
}

/** 创建管理端番剧标签分页、批量新增与治理客户端 */
export function createAdminTagApi(client: HttpClient) {
  return {
    pageTags(query: AdminTagPageQuery): Promise<PageResult<AdminTag>> {
      return client.get<PageResult<AdminTag>>("/admin/tags", {
        params: {
          page: query.page ?? 1,
          size: query.size ?? 20,
          ...(query.status ? { status: query.status } : {}),
          ...(query.featured !== undefined ? { featured: query.featured } : {}),
          ...(query.keyword?.trim() ? { keyword: query.keyword.trim() } : {}),
        },
      });
    },
    createTag(params: TagUpsertParams): Promise<string> {
      return client.post<string>("/admin/tags", params);
    },
    batchCreateTags(names: string[]): Promise<BatchCreateTagsResult> {
      return client.post<BatchCreateTagsResult>("/admin/tags/batch", { names });
    },
    updateTag(tagId: string, params: TagUpsertParams): Promise<void> {
      return client.put<void>(`/admin/tags/${tagId}`, params);
    },
    updateTagStatus(tagId: string, status: EnableStatus): Promise<void> {
      return client.put<void>(`/admin/tags/${tagId}/status`, { status });
    },
    batchUpdateTagStatus(
      tagIds: string[],
      status: EnableStatus,
    ): Promise<void> {
      return client.put<void>("/admin/tags/batch-status", { tagIds, status });
    },
    updateTagFeatured(tagId: string, featured: boolean): Promise<void> {
      return client.put<void>(`/admin/tags/${tagId}/featured`, { featured });
    },
    batchUpdateTagFeatured(tagIds: string[], featured: boolean): Promise<void> {
      return client.put<void>("/admin/tags/batch-featured", {
        tagIds,
        featured,
      });
    },
    deleteTag(tagId: string): Promise<void> {
      return client.delete<void>(`/admin/tags/${tagId}`);
    },
    batchDeleteTags(tagIds: string[]): Promise<void> {
      return client.post<void>("/admin/tags/batch-delete", { tagIds });
    },
  };
}
