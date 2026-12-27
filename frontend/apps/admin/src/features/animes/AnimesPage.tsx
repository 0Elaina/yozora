import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminAnimeListItem,
  ANIME_REGIONS,
  ANIME_SEASONS,
  ANIME_YEAR_MAX,
  ANIME_YEAR_MIN,
  type AnimeRegion,
  type AnimeSeason,
  BROADCAST_STATUSES,
  type BroadcastStatus,
  type ManageablePublishStatus,
  PUBLISH_STATUSES,
  type PublishStatus,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { AlertCircle, Plus, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useSearchParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import {
  adminAnimeApi,
  adminCategoryApi,
  adminQueryClient,
} from "@/lib/client";
import { AnimesToolbar } from "./components/AnimesToolbar";
import { createAnimeColumns } from "./components/anime-columns";

const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);

type PendingAnimeAction =
  | {
      kind: "publish-status";
      mode: "single" | "batch";
      ids: string[];
      label: string;
      targetStatus: ManageablePublishStatus;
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

function parseYear(raw: string | null): number | undefined {
  if (!raw || !/^\d{4}$/.test(raw)) return undefined;
  const parsed = Number.parseInt(raw, 10);
  return parsed >= ANIME_YEAR_MIN && parsed <= ANIME_YEAR_MAX
    ? parsed
    : undefined;
}

function parseEnum<T extends string>(
  raw: string | null,
  allowed: readonly T[],
): T | undefined {
  if (!raw) return undefined;
  return allowed.includes(raw as T) ? (raw as T) : undefined;
}

export function AnimesPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const rawSize = parsePositiveInt(searchParams.get("size"), 20);
  const size = VALID_PAGE_SIZES.has(rawSize) ? rawSize : 20;
  const categoryId = searchParams.get("categoryId")?.trim() || undefined;
  const publishStatus = parseEnum(
    searchParams.get("publishStatus"),
    PUBLISH_STATUSES,
  );
  const broadcastStatus = parseEnum(
    searchParams.get("broadcastStatus"),
    BROADCAST_STATUSES,
  );
  const region = parseEnum(searchParams.get("region"), ANIME_REGIONS);
  const season = parseEnum(searchParams.get("season"), ANIME_SEASONS);
  const year = parseYear(searchParams.get("year"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";

  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [pendingAction, setPendingAction] = useState<PendingAnimeAction | null>(
    null,
  );

  const querySignature = `${page}|${size}|${categoryId ?? ""}|${publishStatus ?? ""}|${broadcastStatus ?? ""}|${region ?? ""}|${season ?? ""}|${year ?? ""}|${keyword}`;
  useEffect(() => {
    void querySignature;
    setRowSelection({});
  }, [querySignature]);

  const updateQuery = (patch: {
    page?: number;
    size?: number;
    categoryId?: string | null;
    publishStatus?: PublishStatus | null;
    broadcastStatus?: BroadcastStatus | null;
    region?: AnimeRegion | null;
    season?: AnimeSeason | null;
    year?: number | null;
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
    if (patch.categoryId !== undefined) {
      if (patch.categoryId) next.set("categoryId", patch.categoryId);
      else next.delete("categoryId");
    }
    if (patch.publishStatus !== undefined) {
      if (patch.publishStatus) next.set("publishStatus", patch.publishStatus);
      else next.delete("publishStatus");
    }
    if (patch.broadcastStatus !== undefined) {
      if (patch.broadcastStatus) {
        next.set("broadcastStatus", patch.broadcastStatus);
      } else {
        next.delete("broadcastStatus");
      }
    }
    if (patch.region !== undefined) {
      if (patch.region) next.set("region", patch.region);
      else next.delete("region");
    }
    if (patch.season !== undefined) {
      if (patch.season) next.set("season", patch.season);
      else next.delete("season");
    }
    if (patch.year !== undefined) {
      if (patch.year !== null) next.set("year", String(patch.year));
      else next.delete("year");
    }
    if (patch.keyword !== undefined) {
      const cleaned = patch.keyword?.trim();
      if (cleaned) next.set("keyword", cleaned);
      else next.delete("keyword");
    }
    setSearchParams(next);
  };

  const categoriesQuery = useQuery({
    queryKey: ["admin", "categories", "options"],
    queryFn: () => adminCategoryApi.pageCategories({ page: 1, size: 100 }),
  });

  const animesQuery = useQuery({
    queryKey: [
      "admin",
      "animes",
      "list",
      {
        page,
        size,
        categoryId,
        publishStatus,
        broadcastStatus,
        region,
        season,
        year,
        keyword,
      },
    ],
    queryFn: () =>
      adminAnimeApi.pageAnimes({
        page,
        size,
        categoryId,
        publishStatus,
        broadcastStatus,
        region,
        season,
        year,
        keyword: keyword || undefined,
      }),
  });

  useEffect(() => {
    if (!animesQuery.data || animesQuery.isFetching) return;
    const totalPages = Math.max(1, Math.ceil(animesQuery.data.total / size));
    if (page > totalPages) {
      const next = new URLSearchParams(searchParams);
      if (totalPages <= 1) next.delete("page");
      else next.set("page", String(totalPages));
      setSearchParams(next, { replace: true });
    }
  }, [
    animesQuery.data,
    animesQuery.isFetching,
    page,
    size,
    searchParams,
    setSearchParams,
  ]);

  const actionMutation = useMutation({
    mutationFn: async (action: PendingAnimeAction) => {
      if (action.kind === "publish-status") {
        if (action.mode === "single") {
          await adminAnimeApi.updatePublishStatus(
            action.ids[0] as string,
            action.targetStatus,
          );
        } else {
          await adminAnimeApi.batchUpdatePublishStatus(
            action.ids,
            action.targetStatus,
          );
        }
      } else if (action.mode === "single") {
        await adminAnimeApi.deleteAnime(action.ids[0] as string);
      } else {
        await adminAnimeApi.batchDeleteAnimes(action.ids);
      }
    },
    onSuccess(_data, action) {
      setRowSelection({});
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
      if (action.kind === "publish-status") {
        toast.success(
          action.targetStatus === "PUBLISHED"
            ? "已上架所选番剧"
            : "已下架所选番剧",
        );
      } else {
        toast.success("番剧已删除");
      }
    },
    onSettled() {
      setPendingAction(null);
    },
  });

  const items = animesQuery.data?.items ?? [];
  const selectedItems = useMemo(
    () => items.filter((item) => Boolean(rowSelection[item.id])),
    [items, rowSelection],
  );

  const handleRequestPublishStatus = useCallback(
    (anime: AdminAnimeListItem, targetStatus: ManageablePublishStatus) => {
      if (targetStatus === "PUBLISHED" && !anime.coverUrl) {
        toast.error("番剧上架前请先在编辑页上传封面图");
        return;
      }
      setPendingAction({
        kind: "publish-status",
        mode: "single",
        ids: [anime.id],
        label: `番剧「${anime.title}」`,
        targetStatus,
      });
    },
    [],
  );

  const handleRequestDelete = useCallback((anime: AdminAnimeListItem) => {
    setPendingAction({
      kind: "delete",
      mode: "single",
      ids: [anime.id],
      label: `番剧「${anime.title}」`,
    });
  }, []);

  const requestBatchPublishStatus = (targetStatus: ManageablePublishStatus) => {
    if (selectedItems.length === 0) return;
    if (selectedItems.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    if (
      targetStatus === "PUBLISHED" &&
      selectedItems.some((item) => !item.coverUrl)
    ) {
      toast.error("所选番剧中存在未配置封面的条目，上架前请先上传封面");
      return;
    }
    setPendingAction({
      kind: "publish-status",
      mode: "batch",
      ids: selectedItems.map((item) => item.id),
      label: `已选的 ${selectedItems.length} 部番剧`,
      targetStatus,
    });
  };

  const requestBatchDelete = () => {
    if (selectedItems.length === 0) return;
    if (selectedItems.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    if (selectedItems.some((item) => item.publishStatus === "PUBLISHED")) {
      toast.error("所选条目包含已上架番剧，请先下架后再删除");
      return;
    }
    setPendingAction({
      kind: "delete",
      mode: "batch",
      ids: selectedItems.map((item) => item.id),
      label: `已选的 ${selectedItems.length} 部番剧`,
    });
  };

  const columns = useMemo(
    () =>
      createAnimeColumns({
        onRequestPublishStatus: handleRequestPublishStatus,
        onRequestDelete: handleRequestDelete,
      }),
    [handleRequestPublishStatus, handleRequestDelete],
  );

  const hasFilters = Boolean(
    keyword ||
      categoryId ||
      publishStatus ||
      broadcastStatus ||
      region ||
      season ||
      year !== undefined,
  );

  let confirmTitle = "";
  let confirmDescription = "";
  if (pendingAction?.kind === "delete") {
    confirmTitle = `确认删除 ${pendingAction.label}？`;
    confirmDescription =
      "删除后将同步移除关联分集与封面/头图资源，且无法在后台恢复。";
  } else if (pendingAction?.kind === "publish-status") {
    confirmTitle =
      pendingAction.targetStatus === "PUBLISHED"
        ? `确认上架 ${pendingAction.label}？`
        : `确认下架 ${pendingAction.label}？`;
    confirmDescription =
      pendingAction.targetStatus === "PUBLISHED"
        ? "上架后将在用户端番剧目录与搜索中公开可见。"
        : "下架后用户端将无法访问该番剧及关联分集，可随时重新上架。";
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          番剧管理
        </h1>
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={animesQuery.isFetching}
            onClick={() => {
              void animesQuery.refetch();
              if (categoriesQuery.isError) {
                void categoriesQuery.refetch();
              }
            }}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${animesQuery.isFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
          <Button type="button" size="sm" asChild>
            <Link to="/animes/new">
              <Plus className="mr-1.5 size-4" />
              新增番剧
            </Link>
          </Button>
        </div>
      </div>

      {categoriesQuery.isError && (
        <Alert variant="destructive" className="items-center">
          <AlertCircle className="size-4" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>分类筛选项加载失败</span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={categoriesQuery.isFetching}
              onClick={() => void categoriesQuery.refetch()}
            >
              重试
            </Button>
          </AlertDescription>
        </Alert>
      )}

      <AnimesToolbar
        categories={categoriesQuery.data?.items ?? []}
        keyword={keyword}
        categoryId={categoryId}
        publishStatus={publishStatus}
        broadcastStatus={broadcastStatus}
        region={region}
        season={season}
        year={year}
        selectedCount={selectedItems.length}
        submitting={actionMutation.isPending}
        onSearch={(nextKeyword, nextYear) =>
          updateQuery({ keyword: nextKeyword, year: nextYear, page: 1 })
        }
        onFilterChange={(patch) => updateQuery({ ...patch, page: 1 })}
        onReset={() =>
          updateQuery({
            categoryId: null,
            publishStatus: null,
            broadcastStatus: null,
            region: null,
            season: null,
            year: null,
            keyword: null,
            page: 1,
          })
        }
        onBatchPublishStatus={requestBatchPublishStatus}
        onBatchDelete={requestBatchDelete}
        onClearSelection={() => setRowSelection({})}
      />

      {animesQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>加载番剧列表失败</span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void animesQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={animesQuery.isLoading}
          isFetching={animesQuery.isFetching}
          emptyText={hasFilters ? "没有匹配的番剧" : "暂无番剧"}
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: animesQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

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
