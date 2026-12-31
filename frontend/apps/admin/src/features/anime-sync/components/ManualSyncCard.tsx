import { useMutation } from "@tanstack/react-query";
import {
  type AnimeSyncResult,
  SYNC_MODE_LABELS,
  SYNC_MODES,
  type SyncMode,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Label } from "@yozora/ui/components/label";
import { Switch } from "@yozora/ui/components/switch";
import { cn } from "@yozora/ui/lib/utils";
import { AlertTriangle, CheckCircle2, Loader2, RefreshCw } from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { toast } from "sonner";
import {
  adminAnimeSyncApi,
  adminAuthStore,
  adminQueryClient,
} from "@/lib/client";

const SYNC_MODE_DESCRIPTIONS: Record<SyncMode, string> = {
  FILL_MISSING: "补全空白字段并更新连载进展与新分集，保留人工修改",
  OVERWRITE_METADATA: "以外部元数据覆写文本字段并更新分集，不改上下架状态",
};

export interface ManualSyncCardProps {
  animeId: string;
  disabled?: boolean;
  onSyncingChange?: (syncing: boolean) => void;
}

/** 已绑定番剧的手动增量同步卡片 */
export function ManualSyncCard({
  animeId,
  disabled,
  onSyncingChange,
}: ManualSyncCardProps) {
  const [syncMode, setSyncMode] = useState<SyncMode>("FILL_MISSING");
  const [syncEpisodes, setSyncEpisodes] = useState(true);
  const [replaceCover, setReplaceCover] = useState(false);
  const [lastResult, setLastResult] = useState<AnimeSyncResult | null>(null);

  const activeAnimeIdRef = useRef(animeId);
  activeAnimeIdRef.current = animeId;

  useEffect(() => {
    void animeId;
    setSyncMode("FILL_MISSING");
    setSyncEpisodes(true);
    setReplaceCover(false);
    setLastResult(null);
  }, [animeId]);

  const syncMutation = useMutation({
    mutationFn: async (input: {
      targetAnimeId: string;
      mode: SyncMode;
      episodes: boolean;
      cover: boolean;
      epoch: number;
    }) => {
      const result = await adminAnimeSyncApi.syncAnime(input.targetAnimeId, {
        syncMode: input.mode,
        syncEpisodes: input.episodes,
        replaceCover: input.mode === "OVERWRITE_METADATA" ? input.cover : false,
      });
      return {
        result,
        targetAnimeId: input.targetAnimeId,
        epoch: input.epoch,
      };
    },
    onSuccess({ result, targetAnimeId, epoch }) {
      if (adminAuthStore.getState().sessionEpoch !== epoch) return;
      if (activeAnimeIdRef.current === targetAnimeId) {
        setLastResult(result);
      }
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes"],
      });
      toast.success("同步完成");
    },
    onSettled(_data, _error, variables) {
      if (adminAuthStore.getState().sessionEpoch !== variables.epoch) return;
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "anime-sync", "mapping", variables.targetAnimeId],
      });
    },
  });

  useEffect(() => {
    onSyncingChange?.(syncMutation.isPending);
  }, [onSyncingChange, syncMutation.isPending]);

  useEffect(() => {
    return () => onSyncingChange?.(false);
  }, [onSyncingChange]);

  const isBusy = Boolean(disabled) || syncMutation.isPending;

  return (
    <motion.section
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, delay: 0.05, ease: [0.22, 1, 0.36, 1] }}
      className="yozora-surface space-y-4 rounded-2xl p-5"
    >
      <div className="space-y-0.5">
        <h2 className="font-display text-base font-semibold">手动同步</h2>
        <p className="text-xs text-muted-foreground">
          拉取最新元数据与分集信息，不会删除已有分集与视频
        </p>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        {SYNC_MODES.map((mode) => {
          const active = syncMode === mode;
          return (
            <button
              key={mode}
              type="button"
              disabled={isBusy}
              onClick={() => {
                setSyncMode(mode);
                if (mode !== "OVERWRITE_METADATA") {
                  setReplaceCover(false);
                }
              }}
              className={cn(
                "rounded-xl border px-4 py-3 text-left transition-all duration-200",
                active
                  ? "border-primary/50 bg-primary/8 ring-1 ring-primary/25"
                  : "border-border/70 bg-background/50 hover:border-primary/30",
              )}
            >
              <div className="text-sm font-medium text-foreground">
                {SYNC_MODE_LABELS[mode]}
              </div>
              <p className="mt-1 text-xs leading-relaxed text-muted-foreground">
                {SYNC_MODE_DESCRIPTIONS[mode]}
              </p>
            </button>
          );
        })}
      </div>

      <div className="grid gap-2.5 sm:grid-cols-2">
        <div className="flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3.5 py-2.5">
          <Label
            htmlFor="manual-sync-episodes"
            className="cursor-pointer text-xs font-normal"
          >
            同步分集列表
          </Label>
          <Switch
            id="manual-sync-episodes"
            checked={syncEpisodes}
            disabled={isBusy}
            onCheckedChange={setSyncEpisodes}
          />
        </div>

        <div
          className={cn(
            "flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3.5 py-2.5 transition-opacity",
            syncMode !== "OVERWRITE_METADATA" && "opacity-55",
          )}
        >
          <Label
            htmlFor="manual-sync-cover"
            className="cursor-pointer text-xs font-normal"
          >
            替换本地封面（仅覆写模式）
          </Label>
          <Switch
            id="manual-sync-cover"
            checked={syncMode === "OVERWRITE_METADATA" && replaceCover}
            disabled={isBusy || syncMode !== "OVERWRITE_METADATA"}
            onCheckedChange={setReplaceCover}
          />
        </div>
      </div>

      <div className="flex justify-end">
        <Button
          type="button"
          disabled={isBusy}
          onClick={() =>
            syncMutation.mutate({
              targetAnimeId: animeId,
              mode: syncMode,
              episodes: syncEpisodes,
              cover: replaceCover,
              epoch: adminAuthStore.getState().sessionEpoch,
            })
          }
        >
          {syncMutation.isPending ? (
            <Loader2 className="mr-1.5 size-4 animate-spin" />
          ) : (
            <RefreshCw className="mr-1.5 size-4" />
          )}
          {syncMutation.isPending ? "同步中" : "立即同步"}
        </Button>
      </div>

      {lastResult && (
        <motion.div
          initial={{ opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
          className="space-y-2 rounded-xl border border-primary/25 bg-primary/5 p-3.5"
        >
          <div className="flex items-center gap-2 text-xs font-medium text-foreground">
            <CheckCircle2 className="size-4 text-primary" />
            <span>同步完成</span>
            <span className="text-muted-foreground tabular-nums">
              新增分集 {lastResult.episodesAdded} · 更新分集{" "}
              {lastResult.episodesUpdated} · 封面
              {lastResult.coverImported ? "已更新" : "未变更"}
            </span>
          </div>
          {lastResult.warning && (
            <div className="flex items-start gap-2 text-xs text-muted-foreground">
              <AlertTriangle className="mt-0.5 size-3.5 shrink-0 text-primary" />
              <span>{lastResult.warning}</span>
            </div>
          )}
        </motion.div>
      )}
    </motion.section>
  );
}
