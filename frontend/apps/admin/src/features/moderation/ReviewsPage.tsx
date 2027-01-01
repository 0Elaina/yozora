import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminReviewItem,
  getErrorMessage,
  MODERABLE_REVIEW_STATUSES,
  type ModerableReviewStatus,
  REVIEW_STATUS_LABELS,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { RefreshCw, Search } from "lucide-react";
import { motion } from "motion/react";
import {
  type FormEvent,
  useCallback,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import { AnimeCombobox } from "@/components/AnimeCombobox";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { UserCombobox } from "@/components/UserCombobox";
import { adminQueryClient, adminReviewApi } from "@/lib/client";
import { ModerationBatchBar } from "./components/ModerationBatchBar";
import { ModerationDateRangeFilter } from "./components/ModerationDateRangeFilter";
import {
  type ActiveFilterChip,
  ModerationFilterChips,
} from "./components/ModerationFilterChips";
import { ReviewDetailSheet } from "./components/ReviewDetailSheet";
import { createReviewColumns } from "./components/review-columns";
import {
  buildUtcDateRange,
  parseEnumParam,
  parseIsoDateParam,
  parsePageSize,
  parsePositiveId,
  parsePositiveInt,
} from "./lib/moderation-utils";

const ALL_VALUE = "__ALL__";

type PendingConfirmAction =
  | { type: "delete-single"; item: AdminReviewItem }
  | { type: "delete-batch"; ids: string[] }
  | { type: "status-batch"; ids: string[]; status: ModerableReviewStatus };

function parseHasContentParam(raw: string | null): boolean | undefined {
  if (raw === "true") return true;
  if (raw === "false") return false;
  return undefined;
}

/** 管理端评价治理页 */
export function ReviewsPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const size = parsePageSize(searchParams.get("size"));
  const animeId = parsePositiveId(searchParams.get("animeId"));
  const userId = parsePositiveId(searchParams.get("userId"));
  const status = parseEnumParam(
    searchParams.get("status"),
    MODERABLE_REVIEW_STATUSES,
  );
  const hasContent = parseHasContentParam(searchParams.get("hasContent"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";
  const dateFrom = parseIsoDateParam(searchParams.get("dateFrom"));
  const dateTo = parseIsoDateParam(searchParams.get("dateTo"));

  const [keywordInput, setKeywordInput] = useState(keyword);
  const [animeLabelHint, setAnimeLabelHint] = useState<{
    id: string;
    label: string;
  } | null>(null);
  const [userLabelHint, setUserLabelHint] = useState<{
    id: string;
    label: string;
  } | null>(null);
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [detailReview, setDetailReview] = useState<AdminReviewItem | null>(
    null,
  );
  const [pendingConfirm, setPendingConfirm] =
    useState<PendingConfirmAction | null>(null);

  const matchedAnimeLabel =
    animeId && animeLabelHint?.id === animeId ? animeLabelHint.label : null;
  const matchedUserLabel =
    userId && userLabelHint?.id === userId ? userLabelHint.label : null;

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

  const querySignature = [
    page,
    size,
    animeId ?? "",
    userId ?? "",
    status ?? "",
    hasContent === undefined ? "" : String(hasContent),
    keyword,
    dateFrom ?? "",
    dateTo ?? "",
  ].join("|");

  useEffect(() => {
    void querySignature;
    setRowSelection({});
  }, [querySignature]);

  const updateQuery = useCallback(
    (patch: {
      page?: number;
      size?: number;
      animeId?: string | null;
      userId?: string | null;
      status?: ModerableReviewStatus | null;
      hasContent?: boolean | null;
      keyword?: string | null;
      dateFrom?: string | null;
      dateTo?: string | null;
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
      if (patch.animeId !== undefined) {
        if (patch.animeId) next.set("animeId", patch.animeId);
        else next.delete("animeId");
      }
      if (patch.userId !== undefined) {
        if (patch.userId) next.set("userId", patch.userId);
        else next.delete("userId");
      }
      if (patch.status !== undefined) {
        if (patch.status) next.set("status", patch.status);
        else next.delete("status");
      }
      if (patch.hasContent !== undefined) {
        if (patch.hasContent === null) next.delete("hasContent");
        else next.set("hasContent", String(patch.hasContent));
      }
      if (patch.keyword !== undefined) {
        const cleaned = patch.keyword?.trim();
        if (cleaned) next.set("keyword", cleaned);
        else next.delete("keyword");
      }
      if (patch.dateFrom !== undefined) {
        if (patch.dateFrom) next.set("dateFrom", patch.dateFrom);
        else next.delete("dateFrom");
      }
      if (patch.dateTo !== undefined) {
        if (patch.dateTo) next.set("dateTo", patch.dateTo);
        else next.delete("dateTo");
      }
      setSearchParams(next);
    },
    [searchParams, setSearchParams],
  );

  const { createdFrom, createdTo } = useMemo(
    () => buildUtcDateRange(dateFrom, dateTo),
    [dateFrom, dateTo],
  );

  const reviewsQuery = useQuery({
    queryKey: [
      "admin",
      "reviews",
      "list",
      {
        page,
        size,
        animeId,
        userId,
        status,
        hasContent,
        keyword,
        createdFrom,
        createdTo,
      },
    ],
    queryFn: () =>
      adminReviewApi.pageReviews({
        page,
        size,
        animeId,
        userId,
        status,
        hasContent,
        keyword: keyword || undefined,
        createdFrom,
        createdTo,
      }),
  });

  const invalidateReviews = useCallback(() => {
    void adminQueryClient.invalidateQueries({ queryKey: ["admin", "reviews"] });
  }, []);

  const singleStatusMutation = useMutation({
    mutationFn: ({
      id,
      targetStatus,
    }: {
      id: string;
      targetStatus: ModerableReviewStatus;
    }) => adminReviewApi.updateStatus(id, targetStatus),
    onSuccess(_data, vars) {
      toast.success(
        vars.targetStatus === "BLOCKED" ? "已屏蔽该评价" : "已恢复评价正常",
      );
      setDetailReview((prev) =>
        prev && prev.id === vars.id
          ? { ...prev, status: vars.targetStatus }
          : prev,
      );
      invalidateReviews();
    },
  });

  const confirmMutation = useMutation({
    mutationFn: async (action: PendingConfirmAction) => {
      if (action.type === "delete-single") {
        await adminReviewApi.deleteReview(action.item.id);
      } else if (action.type === "delete-batch") {
        await adminReviewApi.batchDeleteReviews(action.ids);
      } else {
        await adminReviewApi.batchUpdateStatus(action.ids, action.status);
      }
    },
    onSuccess(_data, action) {
      setPendingConfirm(null);
      setRowSelection({});
      if (action.type === "delete-single") {
        if (detailReview?.id === action.item.id) {
          setDetailReview(null);
        }
        toast.success("已逻辑删除该评价");
      } else if (action.type === "delete-batch") {
        if (detailReview && action.ids.includes(detailReview.id)) {
          setDetailReview(null);
        }
        toast.success(`已批量删除 ${action.ids.length} 条评价`);
      } else {
        if (detailReview && action.ids.includes(detailReview.id)) {
          setDetailReview({ ...detailReview, status: action.status });
        }
        toast.success(
          action.status === "BLOCKED"
            ? `已批量屏蔽 ${action.ids.length} 条评价`
            : `已批量恢复 ${action.ids.length} 条评价`,
        );
      }
      invalidateReviews();
    },
  });

  const items = reviewsQuery.data?.items ?? [];
  const selectedIds = useMemo(() => {
    const idSet = new Set(items.map((item) => item.id));
    return Object.keys(rowSelection).filter(
      (id) => rowSelection[id] && idSet.has(id),
    );
  }, [items, rowSelection]);

  const isBusy = singleStatusMutation.isPending || confirmMutation.isPending;

  const handleSearchSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    updateQuery({ keyword: keywordInput, page: 1 });
  };

  const handleResetAll = useCallback(() => {
    setKeywordInput("");
    setAnimeLabelHint(null);
    setUserLabelHint(null);
    updateQuery({
      animeId: null,
      userId: null,
      status: null,
      hasContent: null,
      keyword: null,
      dateFrom: null,
      dateTo: null,
      page: 1,
    });
  }, [updateQuery]);

  const requestBatchAction = (actionType: "block" | "restore" | "delete") => {
    if (selectedIds.length === 0) return;
    if (selectedIds.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    if (actionType === "delete") {
      setPendingConfirm({ type: "delete-batch", ids: selectedIds });
    } else {
      setPendingConfirm({
        type: "status-batch",
        ids: selectedIds,
        status: actionType === "block" ? "BLOCKED" : "NORMAL",
      });
    }
  };

  const columns = useMemo(
    () =>
      createReviewColumns({
        isBusy,
        onViewDetail: setDetailReview,
        onFilterAnime(nextAnimeId, nextTitle) {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({ animeId: nextAnimeId, page: 1 });
        },
        onFilterUser(nextUserId, label) {
          setUserLabelHint({ id: nextUserId, label });
          updateQuery({ userId: nextUserId, page: 1 });
        },
        onToggleStatus(item, targetStatus) {
          singleStatusMutation.mutate({ id: item.id, targetStatus });
        },
        onRequestDelete(item) {
          setPendingConfirm({ type: "delete-single", item });
        },
      }),
    [isBusy, singleStatusMutation, updateQuery],
  );

  const filterChips = useMemo<ActiveFilterChip[]>(() => {
    const chips: ActiveFilterChip[] = [];
    if (keyword) {
      chips.push({
        key: "keyword",
        label: `关键词：${keyword}`,
        onRemove: () => updateQuery({ keyword: null, page: 1 }),
      });
    }
    if (status) {
      chips.push({
        key: "status",
        label: `状态：${REVIEW_STATUS_LABELS[status]}`,
        onRemove: () => updateQuery({ status: null, page: 1 }),
      });
    }
    if (hasContent !== undefined) {
      chips.push({
        key: "hasContent",
        label: `类型：${hasContent ? "仅看短评" : "仅看纯打分"}`,
        onRemove: () => updateQuery({ hasContent: null, page: 1 }),
      });
    }
    if (animeId) {
      chips.push({
        key: "anime",
        label: `番剧：${matchedAnimeLabel || `#${animeId}`}`,
        onRemove: () => {
          setAnimeLabelHint(null);
          updateQuery({ animeId: null, page: 1 });
        },
      });
    }
    if (userId) {
      chips.push({
        key: "user",
        label: `用户：${matchedUserLabel || `#${userId}`}`,
        onRemove: () => {
          setUserLabelHint(null);
          updateQuery({ userId: null, page: 1 });
        },
      });
    }
    if (dateFrom || dateTo) {
      chips.push({
        key: "date",
        label: `时间：${dateFrom ?? "不限"} ~ ${dateTo ?? "不限"}`,
        onRemove: () => updateQuery({ dateFrom: null, dateTo: null, page: 1 }),
      });
    }
    return chips;
  }, [
    animeId,
    dateFrom,
    dateTo,
    hasContent,
    keyword,
    matchedAnimeLabel,
    matchedUserLabel,
    status,
    updateQuery,
    userId,
  ]);

  const confirmDialogMeta = useMemo(() => {
    if (!pendingConfirm) return null;
    if (pendingConfirm.type === "delete-single") {
      return {
        title: "确认逻辑删除该评价？",
        description:
          "逻辑删除后不可恢复，若删前处于正常状态将同步扣减番剧评分人数与总分统计。",
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    if (pendingConfirm.type === "delete-batch") {
      return {
        title: `确认批量删除 ${pendingConfirm.ids.length} 条评价？`,
        description:
          "逻辑删除不可恢复，系统将同步扣减删前为正常状态的番剧评分统计。",
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    const blocking = pendingConfirm.status === "BLOCKED";
    return {
      title: `确认批量${blocking ? "屏蔽" : "恢复"} ${pendingConfirm.ids.length} 条评价？`,
      description: blocking
        ? "屏蔽后评价将移出公开展示与评分统计，并禁止用户自行修改或删除，后续可随时恢复。"
        : "恢复后评价将重新纳入番剧评分统计与公开短评列表。",
      confirmLabel: blocking ? "确认屏蔽" : "确认恢复",
      variant: "default" as const,
    };
  }, [pendingConfirm]);

  return (
    <div className="space-y-5 pb-16">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            评价治理
          </h1>
          <p className="text-sm text-muted-foreground">
            检索与治理番剧评分与短评，屏蔽记录将自动移出公开展示与评分统计
          </p>
        </div>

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
      </div>

      <motion.section
        initial={{ opacity: 0, y: 6 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
        className="space-y-3 rounded-xl border border-border/80 bg-card p-4"
      >
        <div className="flex flex-wrap items-center gap-2.5">
          <form
            onSubmit={handleSearchSubmit}
            className="flex min-w-60 flex-1 items-center gap-2 sm:max-w-sm"
          >
            <div className="relative flex-1">
              <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={keywordInput}
                onChange={(event) => setKeywordInput(event.target.value)}
                placeholder="搜索短评正文关键词..."
                maxLength={100}
                className="h-9 pl-9"
              />
            </div>
            <Button type="submit" variant="secondary" size="sm" className="h-9">
              搜索
            </Button>
          </form>

          <Select
            value={status ?? ALL_VALUE}
            onValueChange={(value) =>
              updateQuery({
                status:
                  value === ALL_VALUE ? null : (value as ModerableReviewStatus),
                page: 1,
              })
            }
          >
            <SelectTrigger className="h-9 w-32">
              <SelectValue placeholder="全部状态" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
              {MODERABLE_REVIEW_STATUSES.map((item) => (
                <SelectItem key={item} value={item}>
                  {REVIEW_STATUS_LABELS[item]}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select
            value={hasContent === undefined ? ALL_VALUE : String(hasContent)}
            onValueChange={(value) =>
              updateQuery({
                hasContent: value === ALL_VALUE ? null : value === "true",
                page: 1,
              })
            }
          >
            <SelectTrigger className="h-9 w-36">
              <SelectValue placeholder="全部类型" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部类型</SelectItem>
              <SelectItem value="true">仅看短评</SelectItem>
              <SelectItem value="false">仅看纯打分</SelectItem>
            </SelectContent>
          </Select>

          <AnimeCombobox
            value={animeId}
            selectedLabel={matchedAnimeLabel}
            onChange={(nextAnimeId, nextLabel) => {
              setAnimeLabelHint(
                nextAnimeId && nextLabel
                  ? { id: nextAnimeId, label: nextLabel }
                  : null,
              );
              updateQuery({ animeId: nextAnimeId, page: 1 });
            }}
            className="w-56"
          />
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2.5 border-t border-border/60 pt-3">
          <UserCombobox
            value={userId}
            selectedLabel={matchedUserLabel}
            onChange={(nextUserId, nextLabel) => {
              setUserLabelHint(
                nextUserId && nextLabel
                  ? { id: nextUserId, label: nextLabel }
                  : null,
              );
              updateQuery({ userId: nextUserId, page: 1 });
            }}
            className="w-56"
          />

          <ModerationDateRangeFilter
            dateFrom={dateFrom}
            dateTo={dateTo}
            layoutScope="reviews"
            onChange={(next) => updateQuery({ ...next, page: 1 })}
          />
        </div>

        <ModerationFilterChips
          chips={filterChips}
          onResetAll={handleResetAll}
        />
      </motion.section>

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
          emptyText={
            filterChips.length > 0 ? "当前筛选条件下暂无评价" : "暂无评价记录"
          }
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: reviewsQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <ModerationBatchBar
        selectedCount={selectedIds.length}
        restrictLabel="屏蔽"
        submitting={isBusy}
        onBatchRestrict={() => requestBatchAction("block")}
        onBatchRestore={() => requestBatchAction("restore")}
        onBatchDelete={() => requestBatchAction("delete")}
        onClearSelection={() => setRowSelection({})}
      />

      <ReviewDetailSheet
        review={detailReview}
        mutating={isBusy}
        onClose={() => setDetailReview(null)}
        onFilterAnime={(nextAnimeId, nextTitle) => {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({ animeId: nextAnimeId, page: 1 });
        }}
        onFilterUser={(nextUserId, label) => {
          setUserLabelHint({ id: nextUserId, label });
          updateQuery({ userId: nextUserId, page: 1 });
        }}
        onToggleStatus={(item, targetStatus) =>
          singleStatusMutation.mutate({ id: item.id, targetStatus })
        }
        onRequestDelete={(item) =>
          setPendingConfirm({ type: "delete-single", item })
        }
      />

      <ConfirmDialog
        open={Boolean(pendingConfirm)}
        onOpenChange={(open) => {
          if (!open) setPendingConfirm(null);
        }}
        title={confirmDialogMeta?.title ?? ""}
        description={confirmDialogMeta?.description}
        confirmLabel={confirmDialogMeta?.confirmLabel}
        variant={confirmDialogMeta?.variant}
        submitting={confirmMutation.isPending}
        onConfirm={() => {
          if (pendingConfirm) {
            confirmMutation.mutate(pendingConfirm);
          }
        }}
      />
    </div>
  );
}
