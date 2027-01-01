import { useQuery } from "@tanstack/react-query";
import {
  DANMAKU_STATUS_LABELS,
  getErrorMessage,
  MODERABLE_DANMAKU_STATUSES,
  type ModerableDanmakuStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { RefreshCw } from "lucide-react";
import { useMemo } from "react";
import { AdminPageHeader } from "@/components/AdminPageHeader";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminDanmakuApi } from "@/lib/client";
import { createDanmakuColumns } from "./components/danmaku-columns";
import { EpisodeSelect } from "./components/EpisodeSelect";
import { ModerationBatchBar } from "./components/ModerationBatchBar";
import { ModerationFilterCard } from "./components/ModerationFilterCard";
import { parseEnumParam, parsePositiveId } from "./lib/moderation-utils";
import { useModerationActions } from "./lib/useModerationActions";
import { useModerationBase } from "./lib/useModerationBase";

const STATUS_OPTIONS = MODERABLE_DANMAKU_STATUSES.map((value) => ({
  value,
  label: DANMAKU_STATUS_LABELS[value],
}));

/** 管理端弹幕治理页 */
export function DanmakusPage() {
  const base = useModerationBase();
  const episodeId = parsePositiveId(base.searchParams.get("episodeId"));
  const status = parseEnumParam(
    base.searchParams.get("status"),
    MODERABLE_DANMAKU_STATUSES,
  );

  const danmakusQuery = useQuery({
    queryKey: [
      "admin",
      "danmakus",
      "list",
      {
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        episodeId,
        userId: base.userId,
        status,
        keyword: base.keyword,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      },
    ],
    queryFn: () =>
      adminDanmakuApi.pageDanmakus({
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        episodeId,
        userId: base.userId,
        status,
        keyword: base.keyword || undefined,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      }),
  });

  const items = danmakusQuery.isError ? [] : (danmakusQuery.data?.items ?? []);
  const actions = useModerationActions({
    queryKeyPrefix: ["admin", "danmakus"],
    items,
    rowSelection: base.rowSelection,
    clearSelection: () => base.setRowSelection({}),
    restrictStatus: "HIDDEN" as ModerableDanmakuStatus,
    entityName: "弹幕",
    restrictVerb: "隐藏",
    updateStatus: adminDanmakuApi.updateStatus,
    batchUpdateStatus: adminDanmakuApi.batchUpdateStatus,
    deleteOne: adminDanmakuApi.deleteDanmaku,
    batchDelete: adminDanmakuApi.batchDeleteDanmakus,
  });

  const hasFilters = Boolean(
    base.keyword ||
      status ||
      base.animeId ||
      episodeId ||
      base.userId ||
      base.dateFrom ||
      base.dateTo,
  );

  const columns = useMemo(
    () =>
      createDanmakuColumns({
        isBusy: actions.isBusy,
        onFilterAnime: (id) =>
          base.updateQuery({ animeId: id, episodeId: null, page: 1 }),
        onFilterEpisode: (aId, eId) =>
          base.updateQuery({ animeId: aId, episodeId: eId, page: 1 }),
        onFilterUser: (id) => base.updateQuery({ userId: id, page: 1 }),
        onToggleStatus: actions.toggleSingleStatus,
        onRequestDelete: actions.requestSingleDelete,
      }),
    [
      actions.isBusy,
      actions.requestSingleDelete,
      actions.toggleSingleStatus,
      base.updateQuery,
    ],
  );

  const pending = actions.pendingConfirm;
  const confirmMeta = !pending
    ? null
    : pending.type === "delete-single"
      ? {
          title: "确认逻辑删除该弹幕？",
          description: `删除后该弹幕「${pending.item.content.slice(0, 40)}」将永久不可恢复，并同步扣减番剧弹幕统计。`,
          confirmLabel: "确认删除",
          variant: "destructive" as const,
        }
      : pending.type === "delete-batch"
        ? {
            title: `确认批量删除 ${pending.ids.length} 条弹幕？`,
            description:
              "逻辑删除不可恢复，系统将跳过已删除项并同步扣减对应番剧弹幕统计。",
            confirmLabel: "确认删除",
            variant: "destructive" as const,
          }
        : {
            title: `确认批量${pending.status === "HIDDEN" ? "隐藏" : "恢复"} ${pending.ids.length} 条弹幕？`,
            description:
              pending.status === "HIDDEN"
                ? "隐藏后弹幕将从播放器时间轴移除并扣减弹幕统计，后续可随时恢复。"
                : "恢复后弹幕将重新展示在播放器时间轴并计入弹幕统计。",
            confirmLabel: pending.status === "HIDDEN" ? "确认隐藏" : "确认恢复",
            variant: "default" as const,
          };

  return (
    <div className="space-y-6 pb-16">
      <AdminPageHeader
        title="弹幕治理"
        actions={
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={danmakusQuery.isFetching}
            onClick={() => void danmakusQuery.refetch()}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${danmakusQuery.isFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
        }
      />

      <ModerationFilterCard
        layoutScope="danmakus"
        keyword={base.keyword}
        searchPlaceholder="搜索弹幕正文关键词..."
        status={status}
        statusOptions={STATUS_OPTIONS}
        animeId={base.animeId}
        userId={base.userId}
        dateFrom={base.dateFrom}
        dateTo={base.dateTo}
        hasFilters={hasFilters}
        extraChips={
          episodeId
            ? [
                {
                  key: `episode-${episodeId}`,
                  label: `分集 #${episodeId}`,
                  onRemove: () =>
                    base.updateQuery({ episodeId: null, page: 1 }),
                },
              ]
            : undefined
        }
        extraFilters={
          <EpisodeSelect
            animeId={base.animeId}
            value={episodeId}
            onChange={(nextEpisodeId) =>
              base.updateQuery({ episodeId: nextEpisodeId, page: 1 })
            }
            className="w-52"
          />
        }
        onSearch={(next) => base.updateQuery({ keyword: next, page: 1 })}
        onStatusChange={(next) => base.updateQuery({ status: next, page: 1 })}
        onAnimeChange={(next) =>
          base.updateQuery({ animeId: next, episodeId: null, page: 1 })
        }
        onUserChange={(next) => base.updateQuery({ userId: next, page: 1 })}
        onDateChange={(next) => base.updateQuery({ ...next, page: 1 })}
        onReset={() =>
          base.updateQuery({
            animeId: null,
            episodeId: null,
            userId: null,
            status: null,
            keyword: null,
            dateFrom: null,
            dateTo: null,
            page: 1,
          })
        }
      />

      {danmakusQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>
            {getErrorMessage(danmakusQuery.error, "加载弹幕列表失败")}
          </span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void danmakusQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={danmakusQuery.isLoading}
          isFetching={danmakusQuery.isFetching}
          emptyText={hasFilters ? "当前筛选条件下暂无弹幕" : "暂无弹幕记录"}
          rowSelection={base.rowSelection}
          onRowSelectionChange={base.setRowSelection}
          pagination={{
            page: base.page,
            size: base.size,
            total: danmakusQuery.data?.total ?? 0,
            onPageChange: (nextPage) => base.updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              base.updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <ModerationBatchBar
        selectedCount={actions.selectedCount}
        restrictLabel="隐藏"
        submitting={actions.isBusy}
        onBatchRestrict={() => actions.requestBatch("restrict")}
        onBatchRestore={() => actions.requestBatch("restore")}
        onBatchDelete={() => actions.requestBatch("delete")}
        onClearSelection={() => base.setRowSelection({})}
      />

      <ConfirmDialog
        open={Boolean(pending)}
        onOpenChange={(open) => !open && actions.clearConfirm()}
        title={confirmMeta?.title ?? ""}
        description={confirmMeta?.description}
        confirmLabel={confirmMeta?.confirmLabel}
        variant={confirmMeta?.variant}
        submitting={actions.confirmSubmitting}
        onConfirm={actions.executeConfirm}
      />
    </div>
  );
}
