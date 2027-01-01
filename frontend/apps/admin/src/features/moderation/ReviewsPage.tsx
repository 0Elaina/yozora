import { useQuery } from "@tanstack/react-query";
import {
  getErrorMessage,
  MODERABLE_REVIEW_STATUSES,
  type ModerableReviewStatus,
  REVIEW_STATUS_LABELS,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { RefreshCw } from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { AdminPageHeader } from "@/components/AdminPageHeader";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminReviewApi } from "@/lib/client";
import { ModerationBatchBar } from "./components/ModerationBatchBar";
import { ModerationFilterCard } from "./components/ModerationFilterCard";
import { ReviewDetailSheet } from "./components/ReviewDetailSheet";
import { createReviewColumns } from "./components/review-columns";
import { parseEnumParam } from "./lib/moderation-utils";
import { useModerationActions } from "./lib/useModerationActions";
import { useModerationBase } from "./lib/useModerationBase";

const STATUS_OPTIONS = MODERABLE_REVIEW_STATUSES.map((value) => ({
  value,
  label: REVIEW_STATUS_LABELS[value],
}));

/** 管理端评价治理页 */
export function ReviewsPage() {
  const base = useModerationBase();
  const status = parseEnumParam(
    base.searchParams.get("status"),
    MODERABLE_REVIEW_STATUSES,
  );
  const rawHasContent = base.searchParams.get("hasContent");
  const hasContent =
    rawHasContent === "true"
      ? true
      : rawHasContent === "false"
        ? false
        : undefined;
  const [detailReviewId, setDetailReviewId] = useState<string | null>(null);

  const reviewsQuery = useQuery({
    queryKey: [
      "admin",
      "reviews",
      "list",
      {
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        userId: base.userId,
        status,
        hasContent,
        keyword: base.keyword,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      },
    ],
    queryFn: () =>
      adminReviewApi.pageReviews({
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        userId: base.userId,
        status,
        hasContent,
        keyword: base.keyword || undefined,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      }),
  });

  const items = reviewsQuery.isError ? [] : (reviewsQuery.data?.items ?? []);
  const detailReview = useMemo(
    () =>
      detailReviewId
        ? (items.find((item) => item.id === detailReviewId) ?? null)
        : null,
    [detailReviewId, items],
  );

  useEffect(() => {
    if (!reviewsQuery.isFetching && detailReviewId && !detailReview) {
      setDetailReviewId(null);
    }
  }, [detailReview, detailReviewId, reviewsQuery.isFetching]);

  const actions = useModerationActions({
    queryKeyPrefix: ["admin", "reviews"],
    items,
    rowSelection: base.rowSelection,
    clearSelection: () => base.setRowSelection({}),
    restrictStatus: "BLOCKED" as ModerableReviewStatus,
    entityName: "评价",
    restrictVerb: "屏蔽",
    updateStatus: adminReviewApi.updateStatus,
    batchUpdateStatus: adminReviewApi.batchUpdateStatus,
    deleteOne: adminReviewApi.deleteReview,
    batchDelete: adminReviewApi.batchDeleteReviews,
  });

  const hasFilters = Boolean(
    base.keyword ||
      status ||
      hasContent !== undefined ||
      base.animeId ||
      base.userId ||
      base.dateFrom ||
      base.dateTo,
  );

  const columns = useMemo(
    () =>
      createReviewColumns({
        isBusy: actions.isBusy,
        onViewDetail: (item) => setDetailReviewId(item.id),
        onFilterAnime: (id) => base.updateQuery({ animeId: id, page: 1 }),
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
          title: "确认逻辑删除该评价？",
          description:
            "逻辑删除后不可恢复，若删前处于正常状态将同步扣减番剧评分人数与总分统计。",
          confirmLabel: "确认删除",
          variant: "destructive" as const,
        }
      : pending.type === "delete-batch"
        ? {
            title: `确认批量删除 ${pending.ids.length} 条评价？`,
            description:
              "逻辑删除不可恢复，系统将同步扣减删前为正常状态的番剧评分统计。",
            confirmLabel: "确认删除",
            variant: "destructive" as const,
          }
        : {
            title: `确认批量${pending.status === "BLOCKED" ? "屏蔽" : "恢复"} ${pending.ids.length} 条评价？`,
            description:
              pending.status === "BLOCKED"
                ? "屏蔽后评价将移出公开展示与评分统计，并禁止用户自行修改或删除，后续可随时恢复。"
                : "恢复后评价将重新纳入番剧评分统计与公开短评列表。",
            confirmLabel:
              pending.status === "BLOCKED" ? "确认屏蔽" : "确认恢复",
            variant: "default" as const,
          };

  return (
    <div className="space-y-6 pb-16">
      <AdminPageHeader
        title="评价治理"
        actions={
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={reviewsQuery.isFetching}
            onClick={() => void reviewsQuery.refetch()}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${reviewsQuery.isFetching ? "animate-spin" : ""}`}
            />
            刷新
          </Button>
        }
      />

      <ModerationFilterCard
        layoutScope="reviews"
        keyword={base.keyword}
        searchPlaceholder="搜索短评正文关键词..."
        status={status}
        statusOptions={STATUS_OPTIONS}
        animeId={base.animeId}
        userId={base.userId}
        dateFrom={base.dateFrom}
        dateTo={base.dateTo}
        hasFilters={hasFilters}
        extraChips={
          hasContent !== undefined
            ? [
                {
                  key: `content-${String(hasContent)}`,
                  label: hasContent ? "仅看短评" : "仅看纯打分",
                  onRemove: () =>
                    base.updateQuery({ hasContent: null, page: 1 }),
                },
              ]
            : undefined
        }
        extraFilters={
          <Select
            value={hasContent === undefined ? "__ALL__" : String(hasContent)}
            onValueChange={(value) =>
              base.updateQuery({
                hasContent: value === "__ALL__" ? null : value === "true",
                page: 1,
              })
            }
          >
            <SelectTrigger className="h-9 w-36">
              <SelectValue placeholder="全部类型" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="__ALL__">全部类型</SelectItem>
              <SelectItem value="true">仅看短评</SelectItem>
              <SelectItem value="false">仅看纯打分</SelectItem>
            </SelectContent>
          </Select>
        }
        onSearch={(next) => base.updateQuery({ keyword: next, page: 1 })}
        onStatusChange={(next) => base.updateQuery({ status: next, page: 1 })}
        onAnimeChange={(next) => base.updateQuery({ animeId: next, page: 1 })}
        onUserChange={(next) => base.updateQuery({ userId: next, page: 1 })}
        onDateChange={(next) => base.updateQuery({ ...next, page: 1 })}
        onReset={() =>
          base.updateQuery({
            animeId: null,
            userId: null,
            status: null,
            hasContent: null,
            keyword: null,
            dateFrom: null,
            dateTo: null,
            page: 1,
          })
        }
      />

      {reviewsQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>{getErrorMessage(reviewsQuery.error, "加载评价列表失败")}</span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void reviewsQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={reviewsQuery.isLoading}
          isFetching={reviewsQuery.isFetching}
          emptyText={hasFilters ? "当前筛选条件下暂无评价" : "暂无评价记录"}
          rowSelection={base.rowSelection}
          onRowSelectionChange={base.setRowSelection}
          pagination={{
            page: base.page,
            size: base.size,
            total: reviewsQuery.data?.total ?? 0,
            onPageChange: (nextPage) => base.updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              base.updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <ModerationBatchBar
        selectedCount={actions.selectedCount}
        restrictLabel="屏蔽"
        submitting={actions.isBusy}
        onBatchRestrict={() => actions.requestBatch("restrict")}
        onBatchRestore={() => actions.requestBatch("restore")}
        onBatchDelete={() => actions.requestBatch("delete")}
        onClearSelection={() => base.setRowSelection({})}
      />

      <ReviewDetailSheet
        review={detailReview}
        mutating={actions.isBusy}
        onClose={() => setDetailReviewId(null)}
        onFilterAnime={(id) => base.updateQuery({ animeId: id, page: 1 })}
        onFilterUser={(id) => base.updateQuery({ userId: id, page: 1 })}
        onToggleStatus={actions.toggleSingleStatus}
        onRequestDelete={actions.requestSingleDelete}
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
