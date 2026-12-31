import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AdminEpisodeVideoSummary,
  EPISODE_TYPE_LABELS,
  EPISODE_VIDEO_STATUS_LABELS,
  EPISODE_VIDEO_STATUSES,
  type EpisodeVideoStatus,
  getErrorMessage,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { RefreshCw, RotateCcw, Search } from "lucide-react";
import {
  type FormEvent,
  useCallback,
  useEffect,
  useMemo,
  useState,
} from "react";
import { useSearchParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import { DataTable } from "@/components/DataTable";
import { adminEpisodeVideoApi, adminQueryClient } from "@/lib/client";
import {
  EpisodeVideosSheet,
  type EpisodeVideoTarget,
} from "./components/EpisodeVideosSheet";
import { createVideoColumns } from "./components/video-columns";

const ALL_VALUE = "__ALL__";
const VALID_PAGE_SIZES = new Set([10, 20, 50, 100]);
const POLL_INTERVAL_MS = 5_000;

function parsePositiveInt(raw: string | null, fallback: number): number {
  if (!raw) return fallback;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback;
}

function parsePositiveId(raw: string | null): string | undefined {
  if (!raw) return undefined;
  const trimmed = raw.trim();
  return /^[1-9]\d*$/.test(trimmed) ? trimmed : undefined;
}

function parseVideoStatus(raw: string | null): EpisodeVideoStatus | undefined {
  if (!raw) return undefined;
  return EPISODE_VIDEO_STATUSES.includes(raw as EpisodeVideoStatus)
    ? (raw as EpisodeVideoStatus)
    : undefined;
}

/** 管理端全站分集视频转码列表与治理页 */
export function VideosPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const rawSize = parsePositiveInt(searchParams.get("size"), 20);
  const size = VALID_PAGE_SIZES.has(rawSize) ? rawSize : 20;
  const status = parseVideoStatus(searchParams.get("status"));
  const animeId = parsePositiveId(searchParams.get("animeId"));
  const episodeId = parsePositiveId(searchParams.get("episodeId"));

  const [animeIdInput, setAnimeIdInput] = useState(animeId ?? "");
  const [sheetTarget, setSheetTarget] = useState<EpisodeVideoTarget | null>(
    null,
  );
  const [pendingDelete, setPendingDelete] =
    useState<AdminEpisodeVideoSummary | null>(null);

  useEffect(() => {
    setAnimeIdInput(animeId ?? "");
  }, [animeId]);

  const updateQuery = (patch: {
    page?: number;
    size?: number;
    status?: EpisodeVideoStatus | null;
    animeId?: string | null;
    episodeId?: string | null;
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
    if (patch.animeId !== undefined) {
      if (patch.animeId) next.set("animeId", patch.animeId);
      else next.delete("animeId");
    }
    if (patch.episodeId !== undefined) {
      if (patch.episodeId) next.set("episodeId", patch.episodeId);
      else next.delete("episodeId");
    }
    setSearchParams(next);
  };

  const videosQuery = useQuery({
    queryKey: [
      "admin",
      "videos",
      "list",
      { page, size, status, animeId, episodeId },
    ],
    queryFn: () =>
      adminEpisodeVideoApi.pageVideos({
        page,
        size,
        status,
        animeId,
        episodeId,
      }),
    refetchInterval(query) {
      const items = query.state.data?.items;
      return items?.some((item) => item.status === "PROCESSING")
        ? POLL_INTERVAL_MS
        : false;
    },
  });

  const invalidateAll = useCallback(() => {
    void adminQueryClient.invalidateQueries({ queryKey: ["admin", "videos"] });
    void adminQueryClient.invalidateQueries({
      queryKey: ["admin", "episodes"],
    });
  }, []);

  const retryMutation = useMutation({
    mutationFn: (item: AdminEpisodeVideoSummary) =>
      adminEpisodeVideoApi.retryEpisodeVideo(item.episodeId, item.id),
    onSuccess() {
      toast.success("已提交重新转码");
      invalidateAll();
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (item: AdminEpisodeVideoSummary) =>
      adminEpisodeVideoApi.deleteEpisodeVideo(item.episodeId, item.id),
    onSuccess() {
      setPendingDelete(null);
      toast.success("已废弃该视频版本并触发异步清理");
      invalidateAll();
    },
  });

  const items = videosQuery.data?.items ?? [];
  const hasProcessing = items.some((item) => item.status === "PROCESSING");
  const hasFilters = Boolean(status || animeId || episodeId);
  const isBusy = retryMutation.isPending || deleteMutation.isPending;

  const handleFilterSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const trimmed = animeIdInput.trim();
    if (!trimmed) {
      updateQuery({ animeId: null, page: 1 });
      return;
    }
    if (!/^[1-9]\d*$/.test(trimmed)) {
      toast.error("番剧 ID 须为正整数");
      return;
    }
    updateQuery({ animeId: trimmed, page: 1 });
  };

  const handleResetFilters = () => {
    setAnimeIdInput("");
    updateQuery({ status: null, animeId: null, episodeId: null, page: 1 });
  };

  const columns = useMemo(
    () =>
      createVideoColumns({
        isBusy,
        onManageEpisode(item) {
          setSheetTarget({
            episodeId: item.episodeId,
            animeTitle: item.animeTitle,
            episodeType: item.episodeType,
            episodeNumber: item.episodeNumber,
            episodeTitle: item.episodeTitle,
          });
        },
        onRetry(item) {
          retryMutation.mutate(item);
        },
        onRequestDelete(item) {
          setPendingDelete(item);
        },
      }),
    [isBusy, retryMutation],
  );

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="font-display text-2xl font-semibold tracking-tight">
              视频转码
            </h1>
            {hasProcessing && (
              <Badge
                variant="outline"
                className="border-amber-500/35 bg-amber-500/10 text-amber-700 dark:text-amber-300"
              >
                转码中 · 5s 自动刷新
              </Badge>
            )}
          </div>
          <p className="text-sm text-muted-foreground">
            查看全站分集视频转码任务状态，处理失败重试、废弃清理或直接打开分集版本抽屉上传与验片
          </p>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={videosQuery.isFetching}
          onClick={() => void videosQuery.refetch()}
        >
          <RefreshCw
            className={`mr-1.5 size-4 ${videosQuery.isFetching ? "animate-spin" : ""}`}
          />
          刷新
        </Button>
      </div>

      <div className="flex flex-wrap items-center gap-2.5">
        <Select
          value={status ?? ALL_VALUE}
          onValueChange={(value) =>
            updateQuery({
              status:
                value === ALL_VALUE ? null : (value as EpisodeVideoStatus),
              page: 1,
            })
          }
        >
          <SelectTrigger className="w-36">
            <SelectValue placeholder="全部状态" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
            {EPISODE_VIDEO_STATUSES.map((item) => (
              <SelectItem key={item} value={item}>
                {EPISODE_VIDEO_STATUS_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <form onSubmit={handleFilterSubmit} className="flex items-center gap-2">
          <div className="relative">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={animeIdInput}
              onChange={(event) => setAnimeIdInput(event.target.value)}
              placeholder="按番剧 ID 筛选"
              className="w-52 pl-9 font-mono text-xs"
            />
          </div>
          <Button type="submit" variant="secondary" size="sm">
            筛选
          </Button>
        </form>

        {hasFilters && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={handleResetFilters}
          >
            <RotateCcw className="mr-1.5 size-3.5" />
            重置筛选
          </Button>
        )}
      </div>

      {videosQuery.isError ? (
        <div className="flex items-center justify-between rounded-xl border border-border/80 bg-card p-6 text-sm text-muted-foreground">
          <span>
            {getErrorMessage(videosQuery.error, "加载视频转码列表失败")}
          </span>
          <Button
            variant="outline"
            size="sm"
            onClick={() => void videosQuery.refetch()}
          >
            重试
          </Button>
        </div>
      ) : (
        <DataTable
          columns={columns}
          data={items}
          getRowId={(row) => row.id}
          isLoading={videosQuery.isLoading}
          isFetching={videosQuery.isFetching}
          emptyText={
            hasFilters
              ? "当前筛选条件下暂无转码记录"
              : "暂无视频转码记录，可前往「番剧管理 → 分集管理」上传原片"
          }
          pagination={{
            page,
            size,
            total: videosQuery.data?.total ?? 0,
            onPageChange: (nextPage) => updateQuery({ page: nextPage }),
            onSizeChange: (nextSize) =>
              updateQuery({ size: nextSize, page: 1 }),
          }}
        />
      )}

      <EpisodeVideosSheet
        target={sheetTarget}
        onClose={() => setSheetTarget(null)}
      />

      <ConfirmDialog
        open={Boolean(pendingDelete)}
        onOpenChange={(open) => {
          if (!open) setPendingDelete(null);
        }}
        title="废弃并清理该视频版本？"
        description={
          pendingDelete
            ? `确认废弃「${pendingDelete.animeTitle} · ${EPISODE_TYPE_LABELS[pendingDelete.episodeType]} 第 ${pendingDelete.episodeNumber} 集」的视频版本 #${pendingDelete.id}？操作后将触发异步回收原片与公开桶 HLS 文件，不可撤销。`
            : undefined
        }
        confirmLabel="确认废弃"
        variant="destructive"
        submitting={deleteMutation.isPending}
        onConfirm={() => {
          if (pendingDelete) {
            deleteMutation.mutate(pendingDelete);
          }
        }}
      />
    </div>
  );
}
