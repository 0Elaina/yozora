import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminCategory,
  ENABLE_STATUSES,
  type EnableStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Plus, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminCategoryApi, adminQueryClient } from "@/lib/client";
import { CategoriesToolbar } from "./components/CategoriesToolbar";
import { CategoryFormDialog } from "./components/CategoryFormDialog";
import { createCategoryColumns } from "./components/category-columns";

const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);

type PendingCategoryAction =
  | {
      kind: "batch-status";
      ids: string[];
      targetStatus: EnableStatus;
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

export function CategoriesPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const rawSize = parsePositiveInt(searchParams.get("size"), 20);
  const size = VALID_PAGE_SIZES.has(rawSize) ? rawSize : 20;
  const status = parseEnableStatus(searchParams.get("status"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";

  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [formOpen, setFormOpen] = useState(false);
  const [editingCategory, setEditingCategory] = useState<AdminCategory | null>(
    null,
  );
  const [pendingAction, setPendingAction] =
    useState<PendingCategoryAction | null>(null);
  const [pendingStatusIds, setPendingStatusIds] = useState<Set<string>>(
    () => new Set(),
  );

  const querySignature = `${page}|${size}|${status ?? ""}|${keyword}`;
  useEffect(() => {
    void querySignature;
    setRowSelection({});
  }, [querySignature]);

  const updateQuery = (patch: {
    page?: number;
    size?: number;
    status?: EnableStatus | null;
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
    if (patch.keyword !== undefined) {
      const cleaned = patch.keyword?.trim();
      if (cleaned) next.set("keyword", cleaned);
      else next.delete("keyword");
    }
    setSearchParams(next);
  };

  const categoriesQuery = useQuery({
    queryKey: ["admin", "categories", "list", { page, size, status, keyword }],
    queryFn: () =>
      adminCategoryApi.pageCategories({
        page,
        size,
        status,
        keyword: keyword || undefined,
      }),
  });

  // 删除或筛选导致当前页码超过有效末页时自动修正回末页
  useEffect(() => {
    if (!categoriesQuery.data || categoriesQuery.isFetching) return;
    const totalPages = Math.max(
      1,
      Math.ceil(categoriesQuery.data.total / size),
    );
    if (page > totalPages) {
      const next = new URLSearchParams(searchParams);
      if (totalPages <= 1) next.delete("page");
      else next.set("page", String(totalPages));
      setSearchParams(next, { replace: true });
    }
  }, [
    categoriesQuery.data,
    categoriesQuery.isFetching,
    page,
    size,
    searchParams,
    setSearchParams,
  ]);

  const toggleStatusMutation = useMutation({
    mutationFn: ({
      categoryId,
      targetStatus,
    }: {
      categoryId: string;
      targetStatus: EnableStatus;
    }) => adminCategoryApi.updateCategoryStatus(categoryId, targetStatus),
    onMutate({ categoryId }) {
      setPendingStatusIds((prev) => new Set(prev).add(categoryId));
    },
    onSuccess(_data, { targetStatus }) {
      toast.success(targetStatus === "ENABLED" ? "已启用分类" : "已停用分类");
      return adminQueryClient.invalidateQueries({
        queryKey: ["admin", "categories"],
      });
    },
    onSettled(_data, _error, { categoryId }) {
      setPendingStatusIds((prev) => {
        const next = new Set(prev);
        next.delete(categoryId);
        return next;
      });
    },
  });

  const actionMutation = useMutation({
    mutationFn: async (action: PendingCategoryAction) => {
      if (action.kind === "batch-status") {
        await adminCategoryApi.batchUpdateCategoryStatus(
          action.ids,
          action.targetStatus,
        );
      } else if (action.mode === "single") {
        await adminCategoryApi.deleteCategory(action.ids[0] as string);
      } else {
        await adminCategoryApi.batchDeleteCategories(action.ids);
      }
    },
    onSuccess(_data, action) {
      setPendingAction(null);
      setRowSelection({});
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "categories"],
      });
      if (action.kind === "batch-status") {
        toast.success(
          action.targetStatus === "ENABLED"
            ? "已批量启用所选分类"
            : "已批量停用所选分类",
        );
      } else {
        toast.success("分类已删除");
      }
    },
    onSettled() {
      setPendingAction(null);
    },
  });

  const items = categoriesQuery.data?.items ?? [];
  const selectedIds = useMemo(() => {
    const currentIdSet = new Set(items.map((item) => item.id));
    return Object.keys(rowSelection).filter(
      (id) => rowSelection[id] && currentIdSet.has(id),
    );
  }, [items, rowSelection]);

  const toggleStatusMutate = toggleStatusMutation.mutate;
  const handleToggleStatus = useCallback(
    (category: AdminCategory, targetStatus: EnableStatus) => {
      toggleStatusMutate({ categoryId: category.id, targetStatus });
    },
    [toggleStatusMutate],
  );

  const handleEdit = useCallback((category: AdminCategory) => {
    setEditingCategory(category);
    setFormOpen(true);
  }, []);

  const handleDelete = useCallback((category: AdminCategory) => {
    setPendingAction({
      kind: "delete",
      mode: "single",
      ids: [category.id],
      label: `分类「${category.name}」`,
    });
  }, []);

  const requestBatchStatus = (targetStatus: EnableStatus) => {
    if (selectedIds.length === 0) return;
    if (selectedIds.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    setPendingAction({
      kind: "batch-status",
      ids: selectedIds,
      targetStatus,
    });
  };

  const requestBatchDelete = () => {
    if (selectedIds.length === 0) return;
    if (selectedIds.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    setPendingAction({
      kind: "delete",
      mode: "batch",
      ids: selectedIds,
      label: `已选的 ${selectedIds.length} 个分类`,
    });
  };

  const columns = useMemo(
    () =>
      createCategoryColumns({
        disableEdit: categoriesQuery.isFetching,
        pendingStatusIds,
        onToggleStatus: handleToggleStatus,
        onEdit: handleEdit,
        onDelete: handleDelete,
      }),
    [
      categoriesQuery.isFetching,
      pendingStatusIds,
      handleToggleStatus,
      handleEdit,
      handleDelete,
    ],
  );

  const hasFilters = Boolean(status || keyword);

  const confirmTitle =
    pendingAction?.kind === "delete"
      ? `确认删除 ${pendingAction.label}？`
      : pendingAction?.targetStatus === "ENABLED"
        ? `确认批量启用已选的 ${pendingAction.ids.length} 个分类？`
        : `确认批量停用已选的 ${pendingAction?.ids.length ?? 0} 个分类？`;

  const confirmDescription =
    pendingAction?.kind === "delete"
      ? "物理删除后不可恢复。若分类下仍存在未删除的关联番剧，系统将拒绝本次删除。"
      : pendingAction?.targetStatus === "ENABLED"
        ? "启用后将在用户端公开分类列表中展示。"
        : "停用后将从用户端公开分类列表隐藏，已关联的历史番剧不受影响。";

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          分类管理
        </h1>
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={categoriesQuery.isFetching}
            onClick={() => void categoriesQuery.refetch()}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${categoriesQuery.isFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
          <Button
            type="button"
            size="sm"
            onClick={() => {
              setEditingCategory(null);
              setFormOpen(true);
            }}
          >
            <Plus className="mr-1.5 size-4" />
            新增分类
          </Button>
        </div>
      </div>

      <CategoriesToolbar
        keyword={keyword}
        status={status}
        selectedCount={selectedIds.length}
        submitting={actionMutation.isPending}
        onSearch={(nextKeyword) =>
          updateQuery({ keyword: nextKeyword, page: 1 })
        }
        onStatusChange={(nextStatus) =>
          updateQuery({ status: nextStatus, page: 1 })
        }
        onReset={() => updateQuery({ status: null, keyword: null, page: 1 })}
        onBatchStatus={requestBatchStatus}
        onBatchDelete={requestBatchDelete}
        onClearSelection={() => setRowSelection({})}
      />

      {categoriesQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>加载分类列表失败</span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void categoriesQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={categoriesQuery.isLoading}
          isFetching={categoriesQuery.isFetching}
          emptyText={hasFilters ? "没有匹配的分类" : "暂无分类"}
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: categoriesQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <CategoryFormDialog
        open={formOpen}
        category={editingCategory}
        onOpenChange={setFormOpen}
      />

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
