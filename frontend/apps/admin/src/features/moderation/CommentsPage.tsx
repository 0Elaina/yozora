import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminCommentItem,
  COMMENT_STATUS_LABELS,
  COMMENT_TARGET_TYPE_LABELS,
  COMMENT_TARGET_TYPES,
  type CommentTargetType,
  getErrorMessage,
  MODERABLE_COMMENT_STATUSES,
  type ModerableCommentStatus,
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
import { CornerDownRight, RefreshCw, Search, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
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
import { adminCommentApi, adminQueryClient } from "@/lib/client";
import { CommentDetailSheet } from "./components/CommentDetailSheet";
import { createCommentColumns } from "./components/comment-columns";
import { EpisodeSelect } from "./components/EpisodeSelect";
import { ModerationBatchBar } from "./components/ModerationBatchBar";
import { ModerationDateRangeFilter } from "./components/ModerationDateRangeFilter";
import {
  type ActiveFilterChip,
  ModerationFilterChips,
} from "./components/ModerationFilterChips";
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
  | { type: "delete-single"; item: AdminCommentItem }
  | { type: "delete-batch"; ids: string[]; rootCount: number }
  | {
      type: "status-batch";
      ids: string[];
      rootCount: number;
      status: ModerableCommentStatus;
    };

/** 管理端评论治理页 */
export function CommentsPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const size = parsePageSize(searchParams.get("size"));
  const animeId = parsePositiveId(searchParams.get("animeId"));
  const targetType = parseEnumParam(
    searchParams.get("targetType"),
    COMMENT_TARGET_TYPES,
  );
  const targetId = parsePositiveId(searchParams.get("targetId"));
  const rootId = parsePositiveId(searchParams.get("rootId"));
  const userId = parsePositiveId(searchParams.get("userId"));
  const status = parseEnumParam(
    searchParams.get("status"),
    MODERABLE_COMMENT_STATUSES,
  );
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
  const [detailComment, setDetailComment] = useState<AdminCommentItem | null>(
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
    targetType ?? "",
    targetId ?? "",
    rootId ?? "",
    userId ?? "",
    status ?? "",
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
      targetType?: CommentTargetType | null;
      targetId?: string | null;
      rootId?: string | null;
      userId?: string | null;
      status?: ModerableCommentStatus | null;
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
      if (patch.targetType !== undefined) {
        if (patch.targetType) next.set("targetType", patch.targetType);
        else next.delete("targetType");
      }
      if (patch.targetId !== undefined) {
        if (patch.targetId) next.set("targetId", patch.targetId);
        else next.delete("targetId");
      }
      if (patch.rootId !== undefined) {
        if (patch.rootId) next.set("rootId", patch.rootId);
        else next.delete("rootId");
      }
      if (patch.userId !== undefined) {
        if (patch.userId) next.set("userId", patch.userId);
        else next.delete("userId");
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

  const commentsQuery = useQuery({
    queryKey: [
      "admin",
      "comments",
      "list",
      {
        page,
        size,
        animeId,
        targetType,
        targetId,
        rootId,
        userId,
        status,
        keyword,
        createdFrom,
        createdTo,
      },
    ],
    queryFn: () =>
      adminCommentApi.pageComments({
        page,
        size,
        animeId,
        targetType,
        targetId,
        rootId,
        userId,
        status,
        keyword: keyword || undefined,
        createdFrom,
        createdTo,
      }),
  });

  const invalidateComments = useCallback(() => {
    void adminQueryClient.invalidateQueries({
      queryKey: ["admin", "comments"],
    });
  }, []);

  const singleStatusMutation = useMutation({
    mutationFn: ({
      id,
      targetStatus,
    }: {
      id: string;
      targetStatus: ModerableCommentStatus;
    }) => adminCommentApi.updateStatus(id, targetStatus),
    onSuccess(_data, vars) {
      toast.success(
        vars.targetStatus === "BLOCKED" ? "已屏蔽该评论" : "已恢复评论正常",
      );
      setDetailComment((prev) =>
        prev && prev.id === vars.id
          ? { ...prev, status: vars.targetStatus }
          : prev,
      );
      invalidateComments();
    },
  });

  const confirmMutation = useMutation({
    mutationFn: async (action: PendingConfirmAction) => {
      if (action.type === "delete-single") {
        await adminCommentApi.deleteComment(action.item.id);
      } else if (action.type === "delete-batch") {
        await adminCommentApi.batchDeleteComments(action.ids);
      } else {
        await adminCommentApi.batchUpdateStatus(action.ids, action.status);
      }
    },
    onSuccess(_data, action) {
      setPendingConfirm(null);
      setRowSelection({});
      if (action.type === "delete-single") {
        if (detailComment?.id === action.item.id) {
          setDetailComment(null);
        }
        toast.success(
          action.item.rootId === null
            ? "已删除该主楼并级联清理其下回复"
            : "已逻辑删除该评论",
        );
      } else if (action.type === "delete-batch") {
        if (detailComment && action.ids.includes(detailComment.id)) {
          setDetailComment(null);
        }
        toast.success(`已批量删除 ${action.ids.length} 条评论`);
      } else {
        if (detailComment && action.ids.includes(detailComment.id)) {
          setDetailComment({ ...detailComment, status: action.status });
        }
        toast.success(
          action.status === "BLOCKED"
            ? `已批量屏蔽 ${action.ids.length} 条评论`
            : `已批量恢复 ${action.ids.length} 条评论`,
        );
      }
      invalidateComments();
    },
  });

  const items = commentsQuery.data?.items ?? [];
  const selectedItems = useMemo(
    () => items.filter((item) => rowSelection[item.id]),
    [items, rowSelection],
  );
  const selectedIds = useMemo(
    () => selectedItems.map((item) => item.id),
    [selectedItems],
  );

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
      targetType: null,
      targetId: null,
      rootId: null,
      userId: null,
      status: null,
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
    const rootCount = selectedItems.filter(
      (item) => item.rootId === null,
    ).length;
    if (actionType === "delete") {
      setPendingConfirm({
        type: "delete-batch",
        ids: selectedIds,
        rootCount,
      });
    } else {
      setPendingConfirm({
        type: "status-batch",
        ids: selectedIds,
        rootCount,
        status: actionType === "block" ? "BLOCKED" : "NORMAL",
      });
    }
  };

  const columns = useMemo(
    () =>
      createCommentColumns({
        isBusy,
        onViewDetail: setDetailComment,
        onFilterRoot(nextRootId) {
          updateQuery({ rootId: nextRootId, page: 1 });
        },
        onFilterAnime(nextAnimeId, nextTitle) {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({
            animeId: nextAnimeId,
            targetId: null,
            rootId: null,
            page: 1,
          });
        },
        onFilterEpisode(nextAnimeId, nextTitle, nextEpisodeId) {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({
            animeId: nextAnimeId,
            targetType: "EPISODE",
            targetId: nextEpisodeId,
            rootId: null,
            page: 1,
          });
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
        label: `状态：${COMMENT_STATUS_LABELS[status]}`,
        onRemove: () => updateQuery({ status: null, page: 1 }),
      });
    }
    if (targetType) {
      chips.push({
        key: "targetType",
        label: `区域：${COMMENT_TARGET_TYPE_LABELS[targetType]}`,
        onRemove: () =>
          updateQuery({ targetType: null, targetId: null, page: 1 }),
      });
    }
    if (animeId) {
      chips.push({
        key: "anime",
        label: `番剧：${matchedAnimeLabel || `#${animeId}`}`,
        onRemove: () => {
          setAnimeLabelHint(null);
          updateQuery({ animeId: null, targetId: null, page: 1 });
        },
      });
    }
    if (targetId) {
      chips.push({
        key: "targetId",
        label:
          targetType === "EPISODE"
            ? `分集：#${targetId}`
            : `目标：#${targetId}`,
        onRemove: () => updateQuery({ targetId: null, page: 1 }),
      });
    }
    if (rootId) {
      chips.push({
        key: "rootId",
        label: `主楼回复：#${rootId}`,
        onRemove: () => updateQuery({ rootId: null, page: 1 }),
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
    keyword,
    matchedAnimeLabel,
    matchedUserLabel,
    rootId,
    status,
    targetId,
    targetType,
    updateQuery,
    userId,
  ]);

  const confirmDialogMeta = useMemo(() => {
    if (!pendingConfirm) return null;
    if (pendingConfirm.type === "delete-single") {
      const isRoot = pendingConfirm.item.rootId === null;
      return {
        title: isRoot ? "确认逻辑删除该主楼评论？" : "确认逻辑删除该回复？",
        description: isRoot
          ? `删除主楼将级联逻辑删除其下全部未删子回复（当前可见 ${pendingConfirm.item.replyCount} 条），且不可恢复，同时扣减番剧主楼评论数统计。`
          : "逻辑删除后不可恢复，并将同步扣减所属主楼的回复数统计。",
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    if (pendingConfirm.type === "delete-batch") {
      return {
        title: `确认批量删除 ${pendingConfirm.ids.length} 条评论？`,
        description:
          pendingConfirm.rootCount > 0
            ? `所选包含 ${pendingConfirm.rootCount} 条主楼评论，删除将级联逻辑删除这些主楼下的全部未删子回复，且不可恢复。`
            : "逻辑删除不可恢复，系统将同步扣减对应主楼回复数统计。",
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    const blocking = pendingConfirm.status === "BLOCKED";
    return {
      title: `确认批量${blocking ? "屏蔽" : "恢复"} ${pendingConfirm.ids.length} 条评论？`,
      description: blocking
        ? pendingConfirm.rootCount > 0
          ? `所选包含 ${pendingConfirm.rootCount} 条主楼评论。主楼屏蔽后整楼对外隐藏，恢复后子回复无损可见。`
          : "屏蔽后评论将对外隐藏并禁止用户自删，后续可随时恢复。"
        : "恢复后评论将重新对外展示并同步回复/主楼统计。",
      confirmLabel: blocking ? "确认屏蔽" : "确认恢复",
      variant: "default" as const,
    };
  }, [pendingConfirm]);

  const episodeFilterEnabled = Boolean(animeId && targetType === "EPISODE");

  return (
    <div className="space-y-5 pb-16">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            评论治理
          </h1>
          <p className="text-sm text-muted-foreground">
            管理番剧讨论区与分集评论区的主楼与楼中楼回复，支持按主楼追查与批量治理
          </p>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={commentsQuery.isFetching}
          onClick={() => void commentsQuery.refetch()}
        >
          <RefreshCw
            className={`mr-1.5 size-3.5 ${commentsQuery.isFetching ? "animate-spin" : ""}`}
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
                placeholder="搜索评论正文关键词..."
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
                  value === ALL_VALUE
                    ? null
                    : (value as ModerableCommentStatus),
                page: 1,
              })
            }
          >
            <SelectTrigger className="h-9 w-32">
              <SelectValue placeholder="全部状态" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
              {MODERABLE_COMMENT_STATUSES.map((item) => (
                <SelectItem key={item} value={item}>
                  {COMMENT_STATUS_LABELS[item]}
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select
            value={targetType ?? ALL_VALUE}
            onValueChange={(value) => {
              const nextType =
                value === ALL_VALUE ? null : (value as CommentTargetType);
              updateQuery({
                targetType: nextType,
                targetId: nextType === "EPISODE" ? (targetId ?? null) : null,
                page: 1,
              });
            }}
          >
            <SelectTrigger className="h-9 w-36">
              <SelectValue placeholder="全部挂载区" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部挂载区</SelectItem>
              {COMMENT_TARGET_TYPES.map((item) => (
                <SelectItem key={item} value={item}>
                  {COMMENT_TARGET_TYPE_LABELS[item]}
                </SelectItem>
              ))}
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
              updateQuery({ animeId: nextAnimeId, targetId: null, page: 1 });
            }}
            className="w-56"
          />

          {targetType === "EPISODE" && (
            <EpisodeSelect
              animeId={animeId}
              value={episodeFilterEnabled ? targetId : undefined}
              onChange={(nextEpisodeId) =>
                updateQuery({ targetId: nextEpisodeId, page: 1 })
              }
              className="w-52"
            />
          )}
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
            layoutScope="comments"
            onChange={(next) => updateQuery({ ...next, page: 1 })}
          />
        </div>

        <ModerationFilterChips
          chips={filterChips}
          onResetAll={handleResetAll}
        />
      </motion.section>

      <AnimatePresence>
        {rootId && (
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-primary/30 bg-primary/8 px-4 py-3 text-sm"
          >
            <div className="flex items-center gap-2">
              <CornerDownRight className="size-4 shrink-0 text-primary" />
              <span>
                当前仅查看主楼{" "}
                <span className="font-mono font-semibold text-primary">
                  #{rootId}
                </span>{" "}
                下的全部楼中楼子回复（不含主楼本身）
              </span>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8"
              onClick={() => updateQuery({ rootId: null, page: 1 })}
            >
              <X className="mr-1 size-3.5" />
              返回全部评论
            </Button>
          </motion.div>
        )}
      </AnimatePresence>

      {commentsQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>
            {getErrorMessage(commentsQuery.error, "加载评论列表失败")}
          </span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void commentsQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={commentsQuery.isLoading}
          isFetching={commentsQuery.isFetching}
          emptyText={
            rootId
              ? "该主楼下暂无未删除的子回复"
              : filterChips.length > 0
                ? "当前筛选条件下暂无评论"
                : "暂无评论记录"
          }
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: commentsQuery.data?.total ?? 0,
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

      <CommentDetailSheet
        comment={detailComment}
        mutating={isBusy}
        onClose={() => setDetailComment(null)}
        onFilterRoot={(nextRootId) =>
          updateQuery({ rootId: nextRootId, page: 1 })
        }
        onFilterAnime={(nextAnimeId, nextTitle) => {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({
            animeId: nextAnimeId,
            targetId: null,
            rootId: null,
            page: 1,
          });
        }}
        onFilterEpisode={(nextAnimeId, nextTitle, nextEpisodeId) => {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({
            animeId: nextAnimeId,
            targetType: "EPISODE",
            targetId: nextEpisodeId,
            rootId: null,
            page: 1,
          });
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
