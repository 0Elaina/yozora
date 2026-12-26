import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import type { ColumnDef, RowSelectionState } from "@tanstack/react-table";
import {
  ACCOUNT_STATUS_LABELS,
  ACCOUNT_STATUSES,
  type AccountStatus,
  ADMIN_BATCH_LIMIT,
  type AdminUserListItem,
  formatDateTime,
  getAvatarFallback,
  type ManageableAccountStatus,
} from "@yozora/shared";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@yozora/ui/components/alert-dialog";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Ban, CheckCircle2, Eye, RefreshCw, Search, X } from "lucide-react";
import {
  type FormEvent,
  useCallback,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import {
  type AdminTableFeatures,
  createSelectionColumn,
  DataTable,
} from "@/components/DataTable";
import { adminQueryClient, adminUserApi } from "@/lib/client";
import { UserDetailSheet, UserStatusBadge } from "./UserDetailSheet";

const ALL_STATUS_VALUE = "ALL";
const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);

interface PendingStatusAction {
  mode: "single" | "batch";
  userIds: string[];
  label: string;
  targetStatus: ManageableAccountStatus;
}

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

  const [keywordInput, setKeywordInput] = useState(keyword);
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [detailUserId, setDetailUserId] = useState<string | null>(null);
  const [pendingAction, setPendingAction] =
    useState<PendingStatusAction | null>(null);

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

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
    setRowSelection({});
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
    placeholderData: keepPreviousData,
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

  const columns = useMemo<ColumnDef<AdminTableFeatures, AdminUserListItem>[]>(
    () => [
      createSelectionColumn<AdminUserListItem>(),
      {
        id: "user",
        header: "用户",
        cell: ({ row }) => {
          const user = row.original;
          return (
            <div className="flex items-center gap-3">
              <Avatar className="size-8">
                <AvatarImage
                  src={user.avatarUrl ?? undefined}
                  alt={user.nickname}
                />
                <AvatarFallback className="bg-primary/12 text-xs font-semibold text-primary">
                  {getAvatarFallback(user.nickname)}
                </AvatarFallback>
              </Avatar>
              <div className="min-w-0">
                <p className="truncate text-sm font-medium text-foreground">
                  {user.nickname}
                </p>
                <p className="truncate font-mono text-xs text-muted-foreground">
                  @{user.username}
                </p>
              </div>
            </div>
          );
        },
      },
      {
        accessorKey: "status",
        header: "状态",
        cell: ({ row }) => <UserStatusBadge status={row.original.status} />,
      },
      {
        accessorKey: "lastLoginAt",
        header: "最近登录",
        cell: ({ row }) => (
          <span className="font-mono text-xs text-muted-foreground">
            {formatDateTime(row.original.lastLoginAt)}
          </span>
        ),
      },
      {
        accessorKey: "createdAt",
        header: "注册时间",
        cell: ({ row }) => (
          <span className="font-mono text-xs text-muted-foreground">
            {formatDateTime(row.original.createdAt)}
          </span>
        ),
      },
      {
        id: "actions",
        header: () => <div className="text-right">操作</div>,
        cell: ({ row }) => {
          const user = row.original;
          return (
            <div className="flex items-center justify-end gap-1">
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => setDetailUserId(user.id)}
              >
                <Eye className="mr-1 size-3.5" />
                详情
              </Button>
              {user.status === "ACTIVE" ? (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="text-destructive hover:text-destructive"
                  onClick={() =>
                    requestSingleStatus(user.id, user.nickname, "BANNED")
                  }
                >
                  <Ban className="mr-1 size-3.5" />
                  封禁
                </Button>
              ) : (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() =>
                    requestSingleStatus(user.id, user.nickname, "ACTIVE")
                  }
                >
                  <CheckCircle2 className="mr-1 size-3.5" />
                  {user.status === "BANNED" ? "解封" : "恢复"}
                </Button>
              )}
            </div>
          );
        },
      },
    ],
    [requestSingleStatus],
  );

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    updateQuery({ keyword: keywordInput, page: 1 });
  };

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

      {/* 筛选栏 */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-2.5">
          <form onSubmit={handleSearchSubmit} className="relative flex gap-2">
            <div className="relative w-64">
              <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={keywordInput}
                onChange={(event) => setKeywordInput(event.target.value)}
                placeholder="搜索用户名或昵称"
                maxLength={100}
                className="pl-9"
              />
            </div>
            <Button type="submit" variant="secondary" size="sm" className="h-9">
              搜索
            </Button>
          </form>

          <Select
            value={status ?? ALL_STATUS_VALUE}
            onValueChange={(value) =>
              updateQuery({
                status:
                  value === ALL_STATUS_VALUE ? null : (value as AccountStatus),
                page: 1,
              })
            }
          >
            <SelectTrigger className="w-32">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_STATUS_VALUE}>全部状态</SelectItem>
              {ACCOUNT_STATUSES.map((item) => (
                <SelectItem key={item} value={item}>
                  {ACCOUNT_STATUS_LABELS[item]}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          {hasFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => {
                setKeywordInput("");
                updateQuery({ status: null, keyword: null, page: 1 });
              }}
            >
              <X className="mr-1 size-3.5" />
              重置
            </Button>
          )}
        </div>

        {selectedIds.length > 0 && (
          <div className="flex items-center gap-2 rounded-lg border border-border/80 bg-muted/50 px-3 py-1.5 text-sm">
            <span className="text-muted-foreground">
              已选 {selectedIds.length} 项
            </span>
            <Button
              type="button"
              variant="destructive"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={statusMutation.isPending}
              onClick={() => requestBatchStatus("BANNED")}
            >
              批量封禁
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={statusMutation.isPending}
              onClick={() => requestBatchStatus("ACTIVE")}
            >
              批量解封
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 px-2 text-xs text-muted-foreground"
              onClick={() => setRowSelection({})}
            >
              取消
            </Button>
          </div>
        )}
      </div>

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

      <AlertDialog
        open={Boolean(pendingAction)}
        onOpenChange={(open) => {
          if (!open && !statusMutation.isPending) {
            setPendingAction(null);
          }
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              {pendingAction?.targetStatus === "BANNED"
                ? `确认封禁 ${pendingAction.label}？`
                : `确认恢复 ${pendingAction?.label ?? ""} 为正常状态？`}
            </AlertDialogTitle>
            <AlertDialogDescription>
              {pendingAction?.targetStatus === "BANNED"
                ? "封禁后将立即吊销目标账号的全部活跃登录会话，无法继续登录或刷新令牌。"
                : "恢复正常后该用户可重新登录使用平台功能。"}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={statusMutation.isPending}>
              取消
            </AlertDialogCancel>
            <AlertDialogAction
              disabled={statusMutation.isPending}
              onClick={() => {
                if (pendingAction) {
                  statusMutation.mutate(pendingAction);
                }
              }}
            >
              确认
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
