import { useQuery } from "@tanstack/react-query";
import {
  COMMENT_STATUS_LABELS,
  COMMENT_TARGET_TYPE_LABELS,
  COMMENT_TARGET_TYPES,
  getErrorMessage,
  MODERABLE_COMMENT_STATUSES,
  type ModerableCommentStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { CornerDownRight, RefreshCw, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useCallback, useEffect, useMemo, useState } from "react";
import { AdminPageHeader } from "@/components/AdminPageHeader";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminCommentApi } from "@/lib/client";
import { CommentDetailSheet } from "./components/CommentDetailSheet";
import { createCommentColumns } from "./components/comment-columns";
import { EpisodeSelect } from "./components/EpisodeSelect";
import { ModerationBatchBar } from "./components/ModerationBatchBar";
import { ModerationFilterCard } from "./components/ModerationFilterCard";
import { parseEnumParam, parsePositiveId } from "./lib/moderation-utils";
import { useModerationActions } from "./lib/useModerationActions";
import { useModerationBase } from "./lib/useModerationBase";

const STATUS_OPTIONS = MODERABLE_COMMENT_STATUSES.map((value) => ({
  value,
  label: COMMENT_STATUS_LABELS[value],
}));

/** 管理端评论治理页 */
export function CommentsPage() {
  const base = useModerationBase();
  const targetType = parseEnumParam(
    base.searchParams.get("targetType"),
    COMMENT_TARGET_TYPES,
  );
  const targetId = parsePositiveId(base.searchParams.get("targetId"));
  const rootId = parsePositiveId(base.searchParams.get("rootId"));
  const status = parseEnumParam(
    base.searchParams.get("status"),
    MODERABLE_COMMENT_STATUSES,
  );
  const [detailCommentId, setDetailCommentId] = useState<string | null>(null);

  const commentsQuery = useQuery({
    queryKey: [
      "admin",
      "comments",
      "list",
      {
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        targetType,
        targetId,
        rootId,
        userId: base.userId,
        status,
        keyword: base.keyword,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      },
    ],
    queryFn: () =>
      adminCommentApi.pageComments({
        page: base.page,
        size: base.size,
        animeId: base.animeId,
        targetType,
        targetId,
        rootId,
        userId: base.userId,
        status,
        keyword: base.keyword || undefined,
        createdFrom: base.createdFrom,
        createdTo: base.createdTo,
      }),
  });

  const items = commentsQuery.isError ? [] : (commentsQuery.data?.items ?? []);
  const detailComment = useMemo(
    () =>
      detailCommentId
        ? (items.find((item) => item.id === detailCommentId) ?? null)
        : null,
    [detailCommentId, items],
  );

  useEffect(() => {
    if (!commentsQuery.isFetching && detailCommentId && !detailComment) {
      setDetailCommentId(null);
    }
  }, [commentsQuery.isFetching, detailComment, detailCommentId]);

  const actions = useModerationActions({
    queryKeyPrefix: ["admin", "comments"],
    items,
    rowSelection: base.rowSelection,
    clearSelection: () => base.setRowSelection({}),
    restrictStatus: "BLOCKED" as ModerableCommentStatus,
    entityName: "评论",
    restrictVerb: "屏蔽",
    updateStatus: adminCommentApi.updateStatus,
    batchUpdateStatus: adminCommentApi.batchUpdateStatus,
    deleteOne: adminCommentApi.deleteComment,
    batchDelete: adminCommentApi.batchDeleteComments,
    getSingleDeleteToast: (item) =>
      item.rootId === null
        ? "已删除该主楼并级联清理其下回复"
        : "已逻辑删除该评论",
  });

  const openRootReplies = useCallback(
    (id: string) =>
      base.updateQuery({
        rootId: id,
        animeId: null,
        targetType: null,
        targetId: null,
        userId: null,
        status: null,
        keyword: null,
        dateFrom: null,
        dateTo: null,
        page: 1,
      }),
    [base.updateQuery],
  );

  const hasSecondaryFilters = Boolean(
    base.keyword ||
      status ||
      targetType ||
      base.animeId ||
      targetId ||
      base.userId ||
      base.dateFrom ||
      base.dateTo,
  );
  const hasFilters = Boolean(hasSecondaryFilters || rootId);

  const columns = useMemo(
    () =>
      createCommentColumns({
        isBusy: actions.isBusy,
        onViewDetail: (item) => setDetailCommentId(item.id),
        onFilterRoot: openRootReplies,
        onFilterAnime: (id) =>
          base.updateQuery({
            animeId: id,
            targetId: null,
            rootId: null,
            page: 1,
          }),
        onFilterEpisode: (aId, eId) =>
          base.updateQuery({
            animeId: aId,
            targetType: "EPISODE",
            targetId: eId,
            rootId: null,
            page: 1,
          }),
        onFilterUser: (id) => base.updateQuery({ userId: id, page: 1 }),
        onToggleStatus: actions.toggleSingleStatus,
        onRequestDelete: actions.requestSingleDelete,
      }),
    [
      actions.isBusy,
      actions.requestSingleDelete,
      actions.toggleSingleStatus,
      base.updateQuery,
      openRootReplies,
    ],
  );

  const pending = actions.pendingConfirm;
  const pendingRootCount =
    pending && pending.type !== "delete-single"
      ? pending.items.filter((item) => item.rootId === null).length
      : 0;

  const confirmMeta = !pending
    ? null
    : pending.type === "delete-single"
      ? {
          title:
            pending.item.rootId === null
              ? "确认逻辑删除该主楼评论？"
              : "确认逻辑删除该回复？",
          description:
            pending.item.rootId === null
              ? `删除主楼将级联逻辑删除其下全部未删子回复（当前可见 ${pending.item.replyCount} 条），且不可恢复，同时扣减番剧主楼评论数统计。`
              : "逻辑删除后不可恢复，并将同步扣减所属主楼的回复数统计。",
          confirmLabel: "确认删除",
          variant: "destructive" as const,
        }
      : pending.type === "delete-batch"
        ? {
            title: `确认批量删除 ${pending.ids.length} 条评论？`,
            description:
              pendingRootCount > 0
                ? `所选包含 ${pendingRootCount} 条主楼评论，删除将级联逻辑删除这些主楼下的全部未删子回复，且不可恢复。`
                : "逻辑删除不可恢复，系统将同步扣减对应主楼回复数统计。",
            confirmLabel: "确认删除",
            variant: "destructive" as const,
          }
        : {
            title: `确认批量${pending.status === "BLOCKED" ? "屏蔽" : "恢复"} ${pending.ids.length} 条评论？`,
            description:
              pending.status === "BLOCKED"
                ? pendingRootCount > 0
                  ? `所选包含 ${pendingRootCount} 条主楼评论。主楼屏蔽后整楼对外隐藏，恢复后子回复无损可见。`
                  : "屏蔽后评论将对外隐藏并禁止用户自删，后续可随时恢复。"
                : "恢复后正常主楼及其可见子回复将重新对外展示并同步统计（若所属主楼仍被屏蔽，子回复暂不公开）。",
            confirmLabel:
              pending.status === "BLOCKED" ? "确认屏蔽" : "确认恢复",
            variant: "default" as const,
          };

  return (
    <div className="space-y-6 pb-16">
      <AdminPageHeader
        title="评论治理"
        actions={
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
        }
      />

      <ModerationFilterCard
        layoutScope="comments"
        keyword={base.keyword}
        searchPlaceholder="搜索评论正文关键词..."
        status={status}
        statusOptions={STATUS_OPTIONS}
        animeId={base.animeId}
        userId={base.userId}
        dateFrom={base.dateFrom}
        dateTo={base.dateTo}
        hasFilters={hasFilters}
        extraChips={[
          ...(targetType
            ? [
                {
                  key: `target-type-${targetType}`,
                  label: COMMENT_TARGET_TYPE_LABELS[targetType],
                  onRemove: () =>
                    base.updateQuery({
                      targetType: null,
                      targetId: null,
                      page: 1,
                    }),
                },
              ]
            : []),
          ...(targetId
            ? [
                {
                  key: `target-id-${targetId}`,
                  label: `目标 #${targetId}`,
                  onRemove: () => base.updateQuery({ targetId: null, page: 1 }),
                },
              ]
            : []),
        ]}
        extraFilters={
          <>
            <Select
              value={targetType ?? "__ALL__"}
              onValueChange={(value) => {
                const nextType = value === "__ALL__" ? null : value;
                base.updateQuery({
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
                <SelectItem value="__ALL__">全部挂载区</SelectItem>
                {COMMENT_TARGET_TYPES.map((item) => (
                  <SelectItem key={item} value={item}>
                    {COMMENT_TARGET_TYPE_LABELS[item]}
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
            {targetType === "EPISODE" && (
              <EpisodeSelect
                animeId={base.animeId}
                value={base.animeId ? targetId : undefined}
                onChange={(nextEpisodeId) =>
                  base.updateQuery({ targetId: nextEpisodeId, page: 1 })
                }
                className="w-52"
              />
            )}
          </>
        }
        onSearch={(next) => base.updateQuery({ keyword: next, page: 1 })}
        onStatusChange={(next) => base.updateQuery({ status: next, page: 1 })}
        onAnimeChange={(next) =>
          base.updateQuery({ animeId: next, targetId: null, page: 1 })
        }
        onUserChange={(next) => base.updateQuery({ userId: next, page: 1 })}
        onDateChange={(next) => base.updateQuery({ ...next, page: 1 })}
        onReset={() =>
          base.updateQuery({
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
          })
        }
      />

      <AnimatePresence>
        {rootId && (
          <motion.div
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -6 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-primary/30 bg-primary/8 px-4 py-3 text-sm"
          >
            <span className="flex items-center gap-2">
              <CornerDownRight className="size-4 shrink-0 text-primary" />
              当前仅查看主楼{" "}
              <span className="font-mono font-semibold text-primary">
                #{rootId}
              </span>{" "}
              下的楼中楼子回复
              {hasSecondaryFilters
                ? "（已叠加其他筛选条件）"
                : "（不含主楼本身）"}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8"
              onClick={() => base.updateQuery({ rootId: null, page: 1 })}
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
              ? hasSecondaryFilters
                ? "该主楼在当前筛选条件下暂无子回复"
                : "该主楼下暂无未删除的子回复"
              : hasFilters
                ? "当前筛选条件下暂无评论"
                : "暂无评论记录"
          }
          rowSelection={base.rowSelection}
          onRowSelectionChange={base.setRowSelection}
          pagination={{
            page: base.page,
            size: base.size,
            total: commentsQuery.data?.total ?? 0,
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

      <CommentDetailSheet
        comment={detailComment}
        mutating={actions.isBusy}
        onClose={() => setDetailCommentId(null)}
        onFilterRoot={openRootReplies}
        onFilterAnime={(id) =>
          base.updateQuery({
            animeId: id,
            targetId: null,
            rootId: null,
            page: 1,
          })
        }
        onFilterEpisode={(aId, eId) =>
          base.updateQuery({
            animeId: aId,
            targetType: "EPISODE",
            targetId: eId,
            rootId: null,
            page: 1,
          })
        }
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
