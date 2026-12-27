import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ACCOUNT_STATUSES,
  type AccountStatus,
  ADMIN_BATCH_LIMIT,
  type ManageableAccountStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { RefreshCw } from "lucide-react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import { DataTable } from "@/components/DataTable";
import { adminQueryClient, adminUserApi } from "@/lib/client";
import { UserDetailSheet } from "./components/UserDetailSheet";
import {
  type PendingStatusAction,
  UserStatusConfirmDialog,
} from "./components/UserStatusConfirmDialog";
import { UsersToolbar } from "./components/UsersToolbar";
import { createUserColumns } from "./components/user-columns";

const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);

function parsePositiveInt(raw: string | null, fallback: number): number {
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function parseAccountStatus(raw: string | null): AccountStatus | undefined {
  if (!raw) return undefined;
  return ACCOUNT_STATUSES.includes(raw as AccountStatus)
    ? (raw as AccountStatus)
    : undefined;
}

export function UsersPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const rawSize = parsePositiveInt(searchParams.get("size"), 20);
  const size = VALID_PAGE_SIZES.has(rawSize) ? rawSize : 20;
  const status = parseAccountStatus(searchParams.get("status"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";

  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [detailUserId, setDetailUserId] = useState<string | null>(null);
  const [pendingAction, setPendingAction] =
    useState<PendingStatusAction | null>(null);

  const querySignature = `${page}|${size}|${status ?? ""}|${keyword}`;

  // 查询条件或浏览器前进/后退变化时清空勾选，避免跨页误操作
  useEffect(() => {
    void querySignature;
    setRowSelection({});
  }, [querySignature]);

  const updateQuery = (patch: {
    page?: number;
    size?: number;
    status?: AccountStatus | null;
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

  const usersQuery = useQuery({
    queryKey: ["admin", "users", "list", { page, size, status, keyword }],
    queryFn: () =>
      adminUserApi.pageUsers({
        page,
        size,
        status,
        keyword: keyword || undefined,
      }),
  });

  const statusMutation = useMutation({
    mutationFn: async (action: PendingStatusAction) => {
      if (action.mode === "single") {
        await adminUserApi.updateUserStatus(
          action.userIds[0] as string,
          action.targetStatus,
        );
      } else {
        await adminUserApi.batchUpdateUserStatus(
          action.userIds,
          action.targetStatus,
        );
      }
    },
    onSuccess(_data, action) {
      setPendingAction(null);
      if (action.mode === "batch") {
        setRowSelection({});
      }
      void adminQueryClient.invalidateQueries({ queryKey: ["admin", "users"] });
      toast.success(
        action.targetStatus === "BANNED" ? "已封禁所选账号" : "已恢复账号正常",
      );
    },
  });

  const items = usersQuery.data?.items ?? [];
  const selectedIds = useMemo(() => {
    const currentIdSet = new Set(items.map((item) => item.id));
    return Object.keys(rowSelection).filter(
      (id) => rowSelection[id] && currentIdSet.has(id),
    );
  }, [items, rowSelection]);

  const requestSingleStatus = useCallback(
    (
      userId: string,
      nickname: string,
      targetStatus: ManageableAccountStatus,
    ) => {
      setPendingAction({
        mode: "single",
        userIds: [userId],
        label: nickname,
        targetStatus,
      });
    },
    [],
  );

  const requestBatchStatus = (targetStatus: ManageableAccountStatus) => {
    if (selectedIds.length === 0) return;
    if (selectedIds.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    setPendingAction({
      mode: "batch",
      userIds: selectedIds,
      label: `已选的 ${selectedIds.length} 名用户`,
      targetStatus,
    });
  };

  const columns = useMemo(
    () =>
      createUserColumns({
        onViewDetail: setDetailUserId,
        onRequestStatus: requestSingleStatus,
      }),
    [requestSingleStatus],
  );

  const hasFilters = Boolean(status || keyword);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          用户管理
        </h1>
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={usersQuery.isFetching}
          onClick={() => void usersQuery.refetch()}
        >
          <RefreshCw
            className={`mr-1.5 size-3.5 ${usersQuery.isFetching ? "animate-spin" : ""}`}
          />
          刷新
        </Button>
      </div>

      <UsersToolbar
        keyword={keyword}
        status={status}
        selectedCount={selectedIds.length}
        submitting={statusMutation.isPending}
        onSearch={(nextKeyword) =>
          updateQuery({ keyword: nextKeyword, page: 1 })
        }
        onStatusChange={(nextStatus) =>
          updateQuery({ status: nextStatus, page: 1 })
        }
        onReset={() => updateQuery({ status: null, keyword: null, page: 1 })}
        onBatchStatus={requestBatchStatus}
        onClearSelection={() => setRowSelection({})}
      />

      {usersQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>加载用户列表失败</span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void usersQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={usersQuery.isLoading}
          isFetching={usersQuery.isFetching}
          emptyText={hasFilters ? "没有匹配的用户" : "暂无普通用户"}
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: usersQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <UserDetailSheet
        userId={detailUserId}
        onClose={() => setDetailUserId(null)}
        onRequestStatusChange={requestSingleStatus}
        mutating={statusMutation.isPending}
      />

      <UserStatusConfirmDialog
        action={pendingAction}
        submitting={statusMutation.isPending}
        onClose={() => setPendingAction(null)}
        onConfirm={(action) => statusMutation.mutate(action)}
      />
    </div>
  );
}
