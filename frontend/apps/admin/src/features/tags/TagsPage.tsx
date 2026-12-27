import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminTag,
  ENABLE_STATUSES,
  type EnableStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Layers, Plus, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminQueryClient, adminTagApi } from "@/lib/client";
import { TagBatchCreateDialog } from "./components/TagBatchCreateDialog";
import { TagFormDialog } from "./components/TagFormDialog";
import { TagsToolbar } from "./components/TagsToolbar";
import { createTagColumns } from "./components/tag-columns";

const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);

type PendingTagAction =
  | {
      kind: "batch-status";
      ids: string[];
      targetStatus: EnableStatus;
    }
  | {
      kind: "batch-featured";
      ids: string[];
      featured: boolean;
    }
  | {
      kind: "delete";
      mode: "single" | "batch";
      ids: string[];
      label: string;
    };

function parsePositiveInt(raw: string | null, fallback: number): number {
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function parseEnableStatus(raw: string | null): EnableStatus | undefined {
  if (!raw) return undefined;
  return ENABLE_STATUSES.includes(raw as EnableStatus)
    ? (raw as EnableStatus)
    : undefined;
}

function parseOptionalBoolean(raw: string | null): boolean | undefined {
  if (raw === "true") return true;
  if (raw === "false") return false;
  return undefined;
}

export function TagsPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const rawSize = parsePositiveInt(searchParams.get("size"), 20);
  const size = VALID_PAGE_SIZES.has(rawSize) ? rawSize : 20;
  const status = parseEnableStatus(searchParams.get("status"));
  const featured = parseOptionalBoolean(searchParams.get("featured"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";

  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [formOpen, setFormOpen] = useState(false);
  const [batchOpen, setBatchOpen] = useState(false);
  const [editingTag, setEditingTag] = useState<AdminTag | null>(null);
  const [pendingAction, setPendingAction] = useState<PendingTagAction | null>(
    null,
  );
  const [pendingStatusIds, setPendingStatusIds] = useState<Set<string>>(
    () => new Set(),
  );
  const [pendingFeaturedIds, setPendingFeaturedIds] = useState<Set<string>>(
    () => new Set(),
  );

  const querySignature = `${page}|${size}|${status ?? ""}|${featured ?? ""}|${keyword}`;
  useEffect(() => {
    void querySignature;
    setRowSelection({});
  }, [querySignature]);

  const updateQuery = (patch: {
    page?: number;
    size?: number;
    status?: EnableStatus | null;
    featured?: boolean | null;
    keyword?: string | null;
  }) => {
    const next = new URLSearchParams(searchParams);
    if (patch.page !== undefined) {
      if (patch.page <= 1) next.delete("page");
      else next.set("page", String(patch.page));
    }
    if (patch.size !== undefined) {
      if (patch.size === 20) next.delete("size");
      else next.set("size", String(patch.size));
    }
    if (patch.status !== undefined) {
      if (patch.status) next.set("status", patch.status);
      else next.delete("status");
    }
    if (patch.featured !== undefined) {
      if (patch.featured === null) next.delete("featured");
      else next.set("featured", String(patch.featured));
    }
    if (patch.keyword !== undefined) {
      const cleaned = patch.keyword?.trim();
      if (cleaned) next.set("keyword", cleaned);
      else next.delete("keyword");
    }
    setSearchParams(next);
  };

  const tagsQuery = useQuery({
    queryKey: [
      "admin",
      "tags",
      "list",
      { page, size, status, featured, keyword },
    ],
    queryFn: () =>
      adminTagApi.pageTags({
        page,
        size,
        status,
        featured,
        keyword: keyword || undefined,
      }),
  });

  // 删除或筛选导致当前页码超过有效末页时自动修正回末页
  useEffect(() => {
    if (!tagsQuery.data || tagsQuery.isFetching) return;
    const totalPages = Math.max(1, Math.ceil(tagsQuery.data.total / size));
    if (page > totalPages) {
      const next = new URLSearchParams(searchParams);
      if (totalPages <= 1) next.delete("page");
      else next.set("page", String(totalPages));
      setSearchParams(next, { replace: true });
    }
  }, [
    tagsQuery.data,
    tagsQuery.isFetching,
    page,
    size,
    searchParams,
    setSearchParams,
  ]);

  const toggleStatusMutation = useMutation({
    mutationFn: ({
      tagId,
      targetStatus,
    }: {
      tagId: string;
      targetStatus: EnableStatus;
    }) => adminTagApi.updateTagStatus(tagId, targetStatus),
    onMutate({ tagId }) {
      setPendingStatusIds((prev) => new Set(prev).add(tagId));
    },
    onSuccess(_data, { targetStatus }) {
      toast.success(targetStatus === "ENABLED" ? "已启用标签" : "已停用标签");
      return adminQueryClient.invalidateQueries({
        queryKey: ["admin", "tags"],
      });
    },
    onSettled(_data, _error, { tagId }) {
      setPendingStatusIds((prev) => {
        const next = new Set(prev);
        next.delete(tagId);
        return next;
      });
    },
  });

  const toggleFeaturedMutation = useMutation({
    mutationFn: ({ tagId, target }: { tagId: string; target: boolean }) =>
      adminTagApi.updateTagFeatured(tagId, target),
    onMutate({ tagId }) {
      setPendingFeaturedIds((prev) => new Set(prev).add(tagId));
    },
    onSuccess(_data, { target }) {
      toast.success(target ? "已设为推荐标签" : "已取消推荐标签");
      return adminQueryClient.invalidateQueries({
        queryKey: ["admin", "tags"],
      });
    },
    onSettled(_data, _error, { tagId }) {
      setPendingFeaturedIds((prev) => {
        const next = new Set(prev);
        next.delete(tagId);
        return next;
      });
    },
  });

  const actionMutation = useMutation({
    mutationFn: async (action: PendingTagAction) => {
      if (action.kind === "batch-status") {
        await adminTagApi.batchUpdateTagStatus(action.ids, action.targetStatus);
      } else if (action.kind === "batch-featured") {
        await adminTagApi.batchUpdateTagFeatured(action.ids, action.featured);
      } else if (action.mode === "single") {
        await adminTagApi.deleteTag(action.ids[0] as string);
      } else {
        await adminTagApi.batchDeleteTags(action.ids);
      }
    },
    onSuccess(_data, action) {
      setRowSelection({});
      void adminQueryClient.invalidateQueries({ queryKey: ["admin", "tags"] });
      if (action.kind === "batch-status") {
        toast.success(
          action.targetStatus === "ENABLED"
            ? "已批量启用所选标签"
            : "已批量停用所选标签",
        );
      } else if (action.kind === "batch-featured") {
        toast.success(
          action.featured ? "已批量设为推荐标签" : "已批量取消推荐标签",
        );
      } else {
        toast.success("标签已删除");
      }
    },
    onSettled() {
      setPendingAction(null);
    },
  });

  const items = tagsQuery.data?.items ?? [];
  const selectedIds = useMemo(() => {
    const currentIdSet = new Set(items.map((item) => item.id));
    return Object.keys(rowSelection).filter(
      (id) => rowSelection[id] && currentIdSet.has(id),
    );
  }, [items, rowSelection]);

  const toggleStatusMutate = toggleStatusMutation.mutate;
  const handleToggleStatus = useCallback(
    (tag: AdminTag, targetStatus: EnableStatus) => {
      toggleStatusMutate({ tagId: tag.id, targetStatus });
    },
    [toggleStatusMutate],
  );

  const toggleFeaturedMutate = toggleFeaturedMutation.mutate;
  const handleToggleFeatured = useCallback(
    (tag: AdminTag, target: boolean) => {
      toggleFeaturedMutate({ tagId: tag.id, target });
    },
    [toggleFeaturedMutate],
  );

  const handleEdit = useCallback((tag: AdminTag) => {
    setEditingTag(tag);
    setFormOpen(true);
  }, []);

  const handleDelete = useCallback((tag: AdminTag) => {
    setPendingAction({
      kind: "delete",
      mode: "single",
      ids: [tag.id],
      label: `标签「${tag.name}」`,
    });
  }, []);

  const guardBatchLimit = () => {
    if (selectedIds.length === 0) return false;
    if (selectedIds.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return false;
    }
    return true;
  };

  const requestBatchStatus = (targetStatus: EnableStatus) => {
    if (!guardBatchLimit()) return;
    setPendingAction({
      kind: "batch-status",
      ids: selectedIds,
      targetStatus,
    });
  };

  const requestBatchFeatured = (target: boolean) => {
    if (!guardBatchLimit()) return;
    setPendingAction({
      kind: "batch-featured",
      ids: selectedIds,
      featured: target,
    });
  };

  const requestBatchDelete = () => {
    if (!guardBatchLimit()) return;
    setPendingAction({
      kind: "delete",
      mode: "batch",
      ids: selectedIds,
      label: `已选的 ${selectedIds.length} 个标签`,
    });
  };

  const columns = useMemo(
    () =>
      createTagColumns({
        disableEdit: tagsQuery.isFetching,
        pendingStatusIds,
        pendingFeaturedIds,
        onToggleStatus: handleToggleStatus,
        onToggleFeatured: handleToggleFeatured,
        onEdit: handleEdit,
        onDelete: handleDelete,
      }),
    [
      tagsQuery.isFetching,
      pendingStatusIds,
      pendingFeaturedIds,
      handleToggleStatus,
      handleToggleFeatured,
      handleEdit,
      handleDelete,
    ],
  );

  const hasFilters = Boolean(status || featured !== undefined || keyword);

  let confirmTitle = "";
  let confirmDescription = "";
  if (pendingAction?.kind === "delete") {
    confirmTitle = `确认删除 ${pendingAction.label}？`;
    confirmDescription =
      "物理删除后不可恢复，系统将同步解除所选标签与全部番剧的关联。";
  } else if (pendingAction?.kind === "batch-status") {
    confirmTitle =
      pendingAction.targetStatus === "ENABLED"
        ? `确认批量启用已选的 ${pendingAction.ids.length} 个标签？`
        : `确认批量停用已选的 ${pendingAction.ids.length} 个标签？`;
    confirmDescription =
      pendingAction.targetStatus === "ENABLED"
        ? "启用后将在用户端标签筛选与番剧详情中正常展示。"
        : "停用后将从用户端隐藏，不影响历史番剧的标签关联记录。";
  } else if (pendingAction?.kind === "batch-featured") {
    confirmTitle = pendingAction.featured
      ? `确认将已选的 ${pendingAction.ids.length} 个标签设为推荐？`
      : `确认取消已选的 ${pendingAction.ids.length} 个标签的推荐标记？`;
    confirmDescription = pendingAction.featured
      ? "推荐标签将在用户端优先排序与展示。"
      : "取消后恢复为普通标签展示顺序。";
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          标签管理
        </h1>
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={tagsQuery.isFetching}
            onClick={() => void tagsQuery.refetch()}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${tagsQuery.isFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setBatchOpen(true)}
          >
            <Layers className="mr-1.5 size-3.5" />
            批量新增
          </Button>
          <Button
            type="button"
            size="sm"
            onClick={() => {
              setEditingTag(null);
              setFormOpen(true);
            }}
          >
            <Plus className="mr-1.5 size-4" />
            新增标签
          </Button>
        </div>
      </div>

      <TagsToolbar
        keyword={keyword}
        status={status}
        featured={featured}
        selectedCount={selectedIds.length}
        submitting={actionMutation.isPending}
        onSearch={(nextKeyword) =>
          updateQuery({ keyword: nextKeyword, page: 1 })
        }
        onStatusChange={(nextStatus) =>
          updateQuery({ status: nextStatus, page: 1 })
        }
        onFeaturedChange={(nextFeatured) =>
          updateQuery({ featured: nextFeatured, page: 1 })
        }
        onReset={() =>
          updateQuery({
            status: null,
            featured: null,
            keyword: null,
            page: 1,
          })
        }
        onBatchStatus={requestBatchStatus}
        onBatchFeatured={requestBatchFeatured}
        onBatchDelete={requestBatchDelete}
        onClearSelection={() => setRowSelection({})}
      />

      {tagsQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>加载标签列表失败</span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void tagsQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={tagsQuery.isLoading}
          isFetching={tagsQuery.isFetching}
          emptyText={hasFilters ? "没有匹配的标签" : "暂无标签"}
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: tagsQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <TagFormDialog
        open={formOpen}
        tag={editingTag}
        onOpenChange={setFormOpen}
      />

      <TagBatchCreateDialog open={batchOpen} onOpenChange={setBatchOpen} />

      <ConfirmDialog
        open={Boolean(pendingAction)}
        onOpenChange={(open) => {
          if (!open) setPendingAction(null);
        }}
        title={confirmTitle}
        description={confirmDescription}
        confirmLabel={pendingAction?.kind === "delete" ? "确认删除" : "确认"}
        variant={pendingAction?.kind === "delete" ? "destructive" : "default"}
        submitting={actionMutation.isPending}
        onConfirm={() => {
          if (pendingAction) {
            actionMutation.mutate(pendingAction);
          }
        }}
      />
    </div>
  );
}
