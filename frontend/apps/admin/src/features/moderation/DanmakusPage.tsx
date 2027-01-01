import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  ADMIN_BATCH_LIMIT,
  type AdminDanmakuItem,
  DANMAKU_STATUS_LABELS,
  getErrorMessage,
  MODERABLE_DANMAKU_STATUSES,
  type ModerableDanmakuStatus,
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
import { adminDanmakuApi, adminQueryClient } from "@/lib/client";
import { createDanmakuColumns } from "./components/danmaku-columns";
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
  | { type: "delete-single"; item: AdminDanmakuItem }
  | { type: "delete-batch"; ids: string[] }
  | { type: "status-batch"; ids: string[]; status: ModerableDanmakuStatus };

/** 管理端弹幕治理页 */
export function DanmakusPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const size = parsePageSize(searchParams.get("size"));
  const animeId = parsePositiveId(searchParams.get("animeId"));
  const episodeId = parsePositiveId(searchParams.get("episodeId"));
  const userId = parsePositiveId(searchParams.get("userId"));
  const status = parseEnumParam(
    searchParams.get("status"),
    MODERABLE_DANMAKU_STATUSES,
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
    episodeId ?? "",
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
      episodeId?: string | null;
      userId?: string | null;
      status?: ModerableDanmakuStatus | null;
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
      if (patch.episodeId !== undefined) {
        if (patch.episodeId) next.set("episodeId", patch.episodeId);
        else next.delete("episodeId");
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

  const danmakusQuery = useQuery({
    queryKey: [
      "admin",
      "danmakus",
      "list",
      {
        page,
        size,
        animeId,
        episodeId,
        userId,
        status,
        keyword,
        createdFrom,
        createdTo,
      },
    ],
    queryFn: () =>
      adminDanmakuApi.pageDanmakus({
        page,
        size,
        animeId,
        episodeId,
        userId,
        status,
        keyword: keyword || undefined,
        createdFrom,
        createdTo,
      }),
  });

  const invalidateDanmakus = useCallback(() => {
    void adminQueryClient.invalidateQueries({
      queryKey: ["admin", "danmakus"],
    });
  }, []);

  const singleStatusMutation = useMutation({
    mutationFn: ({
      id,
      targetStatus,
    }: {
      id: string;
      targetStatus: ModerableDanmakuStatus;
    }) => adminDanmakuApi.updateStatus(id, targetStatus),
    onSuccess(_data, vars) {
      toast.success(
        vars.targetStatus === "HIDDEN" ? "已隐藏该弹幕" : "已恢复弹幕可见",
      );
      invalidateDanmakus();
    },
  });

  const confirmMutation = useMutation({
    mutationFn: async (action: PendingConfirmAction) => {
      if (action.type === "delete-single") {
        await adminDanmakuApi.deleteDanmaku(action.item.id);
      } else if (action.type === "delete-batch") {
        await adminDanmakuApi.batchDeleteDanmakus(action.ids);
      } else {
        await adminDanmakuApi.batchUpdateStatus(action.ids, action.status);
      }
    },
    onSuccess(_data, action) {
      setPendingConfirm(null);
      setRowSelection({});
      invalidateDanmakus();
      if (action.type === "delete-single") {
        toast.success("已逻辑删除该弹幕");
      } else if (action.type === "delete-batch") {
        toast.success(`已批量删除 ${action.ids.length} 条弹幕`);
      } else {
        toast.success(
          action.status === "HIDDEN"
            ? `已批量隐藏 ${action.ids.length} 条弹幕`
            : `已批量恢复 ${action.ids.length} 条弹幕`,
        );
      }
    },
  });

  const items = danmakusQuery.data?.items ?? [];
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
      episodeId: null,
      userId: null,
      status: null,
      keyword: null,
      dateFrom: null,
      dateTo: null,
      page: 1,
    });
  }, [updateQuery]);

  const requestBatchAction = (actionType: "hide" | "restore" | "delete") => {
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
        status: actionType === "hide" ? "HIDDEN" : "NORMAL",
      });
    }
  };

  const columns = useMemo(
    () =>
      createDanmakuColumns({
        isBusy,
        onFilterAnime(nextAnimeId, nextTitle) {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({ animeId: nextAnimeId, episodeId: null, page: 1 });
        },
        onFilterEpisode(nextAnimeId, nextTitle, nextEpisodeId) {
          setAnimeLabelHint(
            nextTitle ? { id: nextAnimeId, label: nextTitle } : null,
          );
          updateQuery({
            animeId: nextAnimeId,
            episodeId: nextEpisodeId,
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
        label: `状态：${DANMAKU_STATUS_LABELS[status]}`,
        onRemove: () => updateQuery({ status: null, page: 1 }),
      });
    }
    if (animeId) {
      chips.push({
        key: "anime",
        label: `番剧：${matchedAnimeLabel || `#${animeId}`}`,
        onRemove: () => {
          setAnimeLabelHint(null);
          updateQuery({ animeId: null, episodeId: null, page: 1 });
        },
      });
    }
    if (episodeId) {
      chips.push({
        key: "episode",
        label: `分集：#${episodeId}`,
        onRemove: () => updateQuery({ episodeId: null, page: 1 }),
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
    episodeId,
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
        title: "确认逻辑删除该弹幕？",
        description: `删除后该弹幕「${pendingConfirm.item.content.slice(0, 40)}」将永久不可恢复，并同步扣减番剧弹幕统计。`,
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    if (pendingConfirm.type === "delete-batch") {
      return {
        title: `确认批量删除 ${pendingConfirm.ids.length} 条弹幕？`,
        description:
          "逻辑删除不可恢复，系统将跳过已删除项并同步扣减对应番剧弹幕统计。",
        confirmLabel: "确认删除",
        variant: "destructive" as const,
      };
    }
    const hiding = pendingConfirm.status === "HIDDEN";
    return {
      title: `确认批量${hiding ? "隐藏" : "恢复"} ${pendingConfirm.ids.length} 条弹幕？`,
      description: hiding
        ? "隐藏后弹幕将从播放器时间轴移除并扣减弹幕统计，后续可随时恢复。"
        : "恢复后弹幕将重新展示在播放器时间轴并计入弹幕统计。",
      confirmLabel: hiding ? "确认隐藏" : "确认恢复",
      variant: "default" as const,
    };
  }, [pendingConfirm]);

  return (
    <div className="space-y-5 pb-16">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            弹幕治理
          </h1>
          <p className="text-sm text-muted-foreground">
            多维度检索全站分集点播弹幕，支持快速隐藏/恢复、批量治理与下钻追查
          </p>
        </div>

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
                placeholder="搜索弹幕正文关键词..."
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
                    : (value as ModerableDanmakuStatus),
                page: 1,
              })
            }
          >
            <SelectTrigger className="h-9 w-32">
              <SelectValue placeholder="全部状态" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
              {MODERABLE_DANMAKU_STATUSES.map((item) => (
                <SelectItem key={item} value={item}>
                  {DANMAKU_STATUS_LABELS[item]}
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
              updateQuery({ animeId: nextAnimeId, episodeId: null, page: 1 });
            }}
            className="w-56"
          />

          <EpisodeSelect
            animeId={animeId}
            value={episodeId}
            onChange={(nextEpisodeId) =>
              updateQuery({ episodeId: nextEpisodeId, page: 1 })
            }
            className="w-52"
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
            layoutScope="danmakus"
            onChange={(next) => updateQuery({ ...next, page: 1 })}
          />
        </div>

        <ModerationFilterChips
          chips={filterChips}
          onResetAll={handleResetAll}
        />
      </motion.section>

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
          emptyText={
            filterChips.length > 0 ? "当前筛选条件下暂无弹幕" : "暂无弹幕记录"
          }
          rowSelection={rowSelection}
          onRowSelectionChange={setRowSelection}
          pagination={{
            page,
            size,
            total: danmakusQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <ModerationBatchBar
        selectedCount={selectedIds.length}
        restrictLabel="隐藏"
        submitting={isBusy}
        onBatchRestrict={() => requestBatchAction("hide")}
        onBatchRestore={() => requestBatchAction("restore")}
        onBatchDelete={() => requestBatchAction("delete")}
        onClearSelection={() => setRowSelection({})}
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
