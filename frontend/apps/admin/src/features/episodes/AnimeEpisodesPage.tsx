import { useMutation, useQuery } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import {
  type AdminEpisodeListItem,
  EPISODE_BATCH_MAX,
  EPISODE_TYPE_LABELS,
  EPISODE_TYPES,
  type EpisodeType,
  getErrorMessage,
  type ManageablePublishStatus,
  PUBLISH_STATUS_LABELS,
  PUBLISH_STATUSES,
  type PublishStatus,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { StateView } from "@yozora/ui/components/state-view";
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowUpDown,
  ArrowUpFromLine,
  ListPlus,
  Plus,
  RefreshCw,
  RotateCcw,
  Search,
  Trash2,
} from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { type FormEvent, useEffect, useMemo, useState } from "react";
import { useOutletContext, useSearchParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import type { AnimeWorkspaceContext } from "@/features/animes/AnimeWorkspaceLayout";
import {
  EpisodeVideosSheet,
  type EpisodeVideoTarget,
} from "@/features/videos/components/EpisodeVideosSheet";
import { adminEpisodeApi, adminQueryClient } from "@/lib/client";
import { EpisodeBatchCreateDialog } from "./components/EpisodeBatchCreateDialog";
import { EpisodeFormDialog } from "./components/EpisodeFormDialog";
import { EpisodeReorderTable } from "./components/EpisodeReorderTable";
import { createEpisodeColumns } from "./components/episode-columns";

const ALL_VALUE = "__ALL__";

type PendingAction =
  | {
      kind: "publish";
      ids: string[];
      targetStatus: ManageablePublishStatus;
      label: string;
    }
  | {
      kind: "delete";
      ids: string[];
      label: string;
    };

function parseEpisodeTypeParam(raw: string | null): EpisodeType | undefined {
  return EPISODE_TYPES.includes(raw as EpisodeType)
    ? (raw as EpisodeType)
    : undefined;
}

function parsePublishStatusParam(
  raw: string | null,
): PublishStatus | undefined {
  return PUBLISH_STATUSES.includes(raw as PublishStatus)
    ? (raw as PublishStatus)
    : undefined;
}

export function AnimeEpisodesPage() {
  const { anime } = useOutletContext<AnimeWorkspaceContext>();
  const [searchParams, setSearchParams] = useSearchParams();

  const episodeType = parseEpisodeTypeParam(searchParams.get("type"));
  const publishStatus = parsePublishStatusParam(searchParams.get("status"));
  const keyword = searchParams.get("keyword")?.trim() || undefined;
  const hasActiveFilters = Boolean(episodeType || publishStatus || keyword);
  const filterKey = `${anime.id}|${episodeType ?? ""}|${publishStatus ?? ""}|${keyword ?? ""}`;

  const [keywordInput, setKeywordInput] = useState(keyword ?? "");
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});
  const [reorderMode, setReorderMode] = useState(false);
  const [formDialogOpen, setFormDialogOpen] = useState(false);
  const [editingEpisodeId, setEditingEpisodeId] = useState<string | null>(null);
  const [batchDialogOpen, setBatchDialogOpen] = useState(false);
  const [videoTarget, setVideoTarget] = useState<EpisodeVideoTarget | null>(
    null,
  );
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(
    null,
  );

  useEffect(() => {
    setKeywordInput(keyword ?? "");
  }, [keyword]);

  useEffect(() => {
    void filterKey;
    setRowSelection({});
  }, [filterKey]);

  useEffect(() => {
    void anime.id;
    setReorderMode(false);
    setFormDialogOpen(false);
    setEditingEpisodeId(null);
    setBatchDialogOpen(false);
    setVideoTarget(null);
    setPendingAction(null);
  }, [anime.id]);

  const episodesQuery = useQuery({
    queryKey: [
      "admin",
      "episodes",
      "list",
      anime.id,
      { episodeType, publishStatus, keyword },
    ],
    queryFn: () =>
      adminEpisodeApi.listEpisodes(anime.id, {
        episodeType,
        publishStatus,
        keyword,
      }),
    refetchInterval(query) {
      const list = query.state.data;
      return list?.some((item) => item.hasProcessingVideo) ? 5_000 : false;
    },
  });

  const episodes = episodesQuery.data ?? [];

  const updateParams = (patch: {
    type?: string | null;
    status?: string | null;
    keyword?: string | null;
  }) => {
    const next = new URLSearchParams(searchParams);
    for (const [key, value] of Object.entries(patch)) {
      if (!value) {
        next.delete(key);
      } else {
        next.set(key, value);
      }
    }
    setSearchParams(next, { replace: true });
  };

  const handleSearchSubmit = (event: FormEvent) => {
    event.preventDefault();
    updateParams({ keyword: keywordInput.trim() || null });
  };

  const handleResetFilters = () => {
    setKeywordInput("");
    setSearchParams({}, { replace: true });
  };

  const selectedEpisodes = useMemo(
    () => episodes.filter((item) => Boolean(rowSelection[item.id])),
    [episodes, rowSelection],
  );
  const selectedIds = useMemo(
    () => selectedEpisodes.map((item) => item.id),
    [selectedEpisodes],
  );
  const selectedHasPublished = useMemo(
    () => selectedEpisodes.some((item) => item.publishStatus === "PUBLISHED"),
    [selectedEpisodes],
  );

  const publishMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async ({
      ids,
      targetStatus,
    }: {
      ids: string[];
      targetStatus: ManageablePublishStatus;
    }) => {
      let completedCount = 0;
      try {
        if (ids.length === 1 && ids[0]) {
          await adminEpisodeApi.updatePublishStatus(ids[0], targetStatus);
          return;
        }
        for (let offset = 0; offset < ids.length; offset += EPISODE_BATCH_MAX) {
          const chunk = ids.slice(offset, offset + EPISODE_BATCH_MAX);
          await adminEpisodeApi.batchUpdatePublishStatus(chunk, targetStatus);
          completedCount += chunk.length;
        }
      } catch (error) {
        if (completedCount > 0) {
          setRowSelection({});
          toast.error(
            `前 ${completedCount} 集已提交，后续批次失败（${getErrorMessage(error)}），请以刷新后的列表为准`,
          );
        } else {
          toast.error(getErrorMessage(error));
        }
        throw error;
      }
    },
    onSuccess(_data, { ids, targetStatus }) {
      setRowSelection({});
      toast.success(
        ids.length === 1
          ? targetStatus === "PUBLISHED"
            ? "分集已上架"
            : "分集已下架"
          : targetStatus === "PUBLISHED"
            ? `已批量上架 ${ids.length} 集`
            : `已批量下架 ${ids.length} 集`,
      );
    },
    onSettled() {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes", "list", anime.id],
      });
      setPendingAction(null);
    },
  });

  const deleteMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (ids: string[]) => {
      let completedCount = 0;
      try {
        if (ids.length === 1 && ids[0]) {
          await adminEpisodeApi.deleteEpisode(ids[0]);
          return;
        }
        for (let offset = 0; offset < ids.length; offset += EPISODE_BATCH_MAX) {
          const chunk = ids.slice(offset, offset + EPISODE_BATCH_MAX);
          await adminEpisodeApi.batchDeleteEpisodes(chunk);
          completedCount += chunk.length;
        }
      } catch (error) {
        if (completedCount > 0) {
          setRowSelection({});
          toast.error(
            `前 ${completedCount} 集已提交删除，后续批次失败（${getErrorMessage(error)}），请以刷新后的列表为准`,
          );
        } else {
          toast.error(getErrorMessage(error));
        }
        throw error;
      }
    },
    onSuccess(_data, ids) {
      setRowSelection({});
      toast.success(
        ids.length === 1 ? "分集已删除" : `已批量删除 ${ids.length} 集`,
      );
    },
    onSettled() {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes", "list", anime.id],
      });
      setPendingAction(null);
    },
  });

  const columns = useMemo(
    () =>
      createEpisodeColumns({
        isRefreshing: episodesQuery.isFetching,
        onManageVideos(episode: AdminEpisodeListItem) {
          setVideoTarget({
            episodeId: episode.id,
            animeTitle: anime.title,
            episodeType: episode.episodeType,
            episodeNumber: episode.episodeNumber,
            episodeTitle: episode.title,
          });
        },
        onEdit(episode: AdminEpisodeListItem) {
          setEditingEpisodeId(episode.id);
          setFormDialogOpen(true);
        },
        onRequestPublishStatus(episode, targetStatus) {
          setPendingAction({
            kind: "publish",
            ids: [episode.id],
            targetStatus,
            label: `${EPISODE_TYPE_LABELS[episode.episodeType]} 第 ${episode.episodeNumber} 集`,
          });
        },
        onRequestDelete(episode) {
          setPendingAction({
            kind: "delete",
            ids: [episode.id],
            label: `${EPISODE_TYPE_LABELS[episode.episodeType]} 第 ${episode.episodeNumber} 集`,
          });
        },
      }),
    [anime.title, episodesQuery.isFetching],
  );

  if (episodesQuery.isError && episodes.length === 0) {
    return (
      <StateView
        icon={<AlertCircle className="size-5" />}
        title="加载分集列表失败"
        description="请稍后重试"
        action={
          <Button onClick={() => void episodesQuery.refetch()}>重新加载</Button>
        }
      />
    );
  }

  const canEnterReorder =
    !hasActiveFilters &&
    episodesQuery.fetchStatus === "idle" &&
    !episodesQuery.isError &&
    episodes.length >= 2;
  const reorderHint = hasActiveFilters
    ? "请先重置筛选条件后再调整全量分集顺序"
    : episodesQuery.isError
      ? "分集列表刷新失败，请先重试"
      : episodes.length < 2
        ? "至少需要 2 集才可调整排序"
        : undefined;

  return (
    <AnimatePresence mode="wait" initial={false}>
      {reorderMode ? (
        <motion.div
          key="reorder"
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -6 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
        >
          <EpisodeReorderTable
            key={anime.id}
            animeId={anime.id}
            episodes={episodes}
            onExit={() => setReorderMode(false)}
          />
        </motion.div>
      ) : (
        <motion.div
          key="list"
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -6 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
          className="space-y-4"
        >
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2">
              <form
                onSubmit={handleSearchSubmit}
                className="flex items-center gap-1.5"
              >
                <div className="relative">
                  <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
                  <Input
                    value={keywordInput}
                    onChange={(event) => setKeywordInput(event.target.value)}
                    placeholder="搜索集号或标题"
                    maxLength={100}
                    className="h-9 w-48 pl-9 sm:w-56"
                  />
                </div>
                <Button
                  type="submit"
                  variant="secondary"
                  size="sm"
                  className="h-9"
                >
                  搜索
                </Button>
              </form>

              <Select
                value={episodeType ?? ALL_VALUE}
                onValueChange={(value) =>
                  updateParams({ type: value === ALL_VALUE ? null : value })
                }
              >
                <SelectTrigger className="h-9 w-28">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value={ALL_VALUE}>全部类型</SelectItem>
                  {EPISODE_TYPES.map((item) => (
                    <SelectItem key={item} value={item}>
                      {EPISODE_TYPE_LABELS[item]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>

              <Select
                value={publishStatus ?? ALL_VALUE}
                onValueChange={(value) =>
                  updateParams({ status: value === ALL_VALUE ? null : value })
                }
              >
                <SelectTrigger className="h-9 w-28">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
                  {PUBLISH_STATUSES.map((item) => (
                    <SelectItem key={item} value={item}>
                      {PUBLISH_STATUS_LABELS[item]}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>

              {hasActiveFilters && (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className="h-9 text-muted-foreground"
                  onClick={handleResetFilters}
                >
                  <RotateCcw className="mr-1.5 size-3.5" />
                  重置
                </Button>
              )}
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="icon"
                className="size-9 bg-card"
                aria-label="刷新分集列表"
                disabled={episodesQuery.isFetching}
                onClick={() => void episodesQuery.refetch()}
              >
                <RefreshCw
                  className={
                    episodesQuery.isFetching ? "size-4 animate-spin" : "size-4"
                  }
                />
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-9 bg-card"
                disabled={!canEnterReorder}
                title={reorderHint}
                onClick={() => {
                  setRowSelection({});
                  setReorderMode(true);
                }}
              >
                <ArrowUpDown className="mr-1.5 size-3.5" />
                排序
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-9 bg-card"
                onClick={() => setBatchDialogOpen(true)}
              >
                <ListPlus className="mr-1.5 size-3.5" />
                批量新增
              </Button>
              <Button
                type="button"
                size="sm"
                className="h-9"
                onClick={() => {
                  setEditingEpisodeId(null);
                  setFormDialogOpen(true);
                }}
              >
                <Plus className="mr-1.5 size-4" />
                新增分集
              </Button>
            </div>
          </div>

          {episodesQuery.isError && (
            <Alert variant="destructive" className="items-center">
              <AlertCircle className="size-4" />
              <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                <span>分集列表刷新失败，当前展示的可能不是最新数据</span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={episodesQuery.isFetching}
                  onClick={() => void episodesQuery.refetch()}
                >
                  重试
                </Button>
              </AlertDescription>
            </Alert>
          )}

          <AnimatePresence initial={false}>
            {selectedIds.length > 0 && (
              <motion.div
                key="episodes-batch-bar"
                initial={{ opacity: 0, y: -6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -4 }}
                transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
                className="admin-card flex flex-wrap items-center justify-between gap-3 rounded-xl px-4 py-2.5 text-sm"
              >
                <div className="flex flex-wrap items-center gap-2">
                  <span>
                    已选{" "}
                    <strong className="font-mono">{selectedIds.length}</strong>{" "}
                    集
                  </span>
                  {selectedHasPublished && (
                    <span className="text-xs text-muted-foreground">
                      （含已上架分集，需先下架才可批量删除）
                    </span>
                  )}
                </div>
                <div className="flex items-center gap-1.5">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={episodesQuery.isFetching}
                    onClick={() =>
                      setPendingAction({
                        kind: "publish",
                        ids: selectedIds,
                        targetStatus: "PUBLISHED",
                        label: `所选 ${selectedIds.length} 集`,
                      })
                    }
                  >
                    <ArrowUpFromLine className="mr-1 size-3.5" />
                    批量上架
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={episodesQuery.isFetching}
                    onClick={() =>
                      setPendingAction({
                        kind: "publish",
                        ids: selectedIds,
                        targetStatus: "OFFLINE",
                        label: `所选 ${selectedIds.length} 集`,
                      })
                    }
                  >
                    <ArrowDownToLine className="mr-1 size-3.5" />
                    批量下架
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={selectedHasPublished || episodesQuery.isFetching}
                    title={
                      selectedHasPublished
                        ? "所选项包含已上架分集，请先下架后再删除"
                        : undefined
                    }
                    className="text-destructive hover:text-destructive"
                    onClick={() =>
                      setPendingAction({
                        kind: "delete",
                        ids: selectedIds,
                        label: `所选 ${selectedIds.length} 集`,
                      })
                    }
                  >
                    <Trash2 className="mr-1 size-3.5" />
                    批量删除
                  </Button>
                </div>
              </motion.div>
            )}
          </AnimatePresence>

          <DataTable
            columns={columns}
            data={episodes}
            getRowId={(row) => row.id}
            isLoading={episodesQuery.isPending}
            isFetching={episodesQuery.isFetching}
            emptyText={
              hasActiveFilters
                ? "当前筛选条件下暂无分集"
                : "该番剧暂无分集，点击右上角新增或批量创建"
            }
            rowSelection={rowSelection}
            onRowSelectionChange={setRowSelection}
          />

          {!episodesQuery.isPending && episodes.length > 0 && (
            <p className="px-1 text-sm text-muted-foreground">
              共 {episodes.length} 集 · 按排序权重升序展示
            </p>
          )}

          <EpisodeFormDialog
            open={formDialogOpen}
            animeId={anime.id}
            episodeId={editingEpisodeId}
            onOpenChange={(open) => {
              setFormDialogOpen(open);
              if (!open) setEditingEpisodeId(null);
            }}
          />

          <EpisodeBatchCreateDialog
            open={batchDialogOpen}
            animeId={anime.id}
            onOpenChange={setBatchDialogOpen}
          />

          <EpisodeVideosSheet
            target={videoTarget}
            onClose={() => setVideoTarget(null)}
          />

          <ConfirmDialog
            open={Boolean(pendingAction)}
            onOpenChange={(open) => {
              if (!open) setPendingAction(null);
            }}
            title={
              pendingAction?.kind === "delete"
                ? `确认删除「${pendingAction.label}」？`
                : pendingAction?.targetStatus === "PUBLISHED"
                  ? `确认上架「${pendingAction.label}」？`
                  : `确认下架「${pendingAction?.label ?? ""}」？`
            }
            description={
              pendingAction?.kind === "delete"
                ? "删除后该分集将不可恢复，关联视频版本将转入冷却清理队列。"
                : pendingAction?.targetStatus === "PUBLISHED"
                  ? "上架后当所属番剧已上架时，该分集将在用户端可见。"
                  : "下架后用户端将无法查看与播放该分集，可随时重新上架。"
            }
            variant={
              pendingAction?.kind === "delete" ? "destructive" : "default"
            }
            submitting={publishMutation.isPending || deleteMutation.isPending}
            onConfirm={() => {
              if (!pendingAction) return;
              if (pendingAction.kind === "delete") {
                deleteMutation.mutate(pendingAction.ids);
              } else {
                publishMutation.mutate({
                  ids: pendingAction.ids,
                  targetStatus: pendingAction.targetStatus,
                });
              }
            }}
          />
        </motion.div>
      )}
    </AnimatePresence>
  );
}
