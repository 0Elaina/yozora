import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AdminEpisodeVideoVersion,
  EPISODE_TYPE_LABELS,
  type EpisodeType,
  getErrorMessage,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@yozora/ui/components/sheet";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { AlertCircle, Film, RefreshCw } from "lucide-react";
import { useCallback, useState } from "react";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import {
  adminEpisodeVideoApi,
  adminQueryClient,
  useAdminAuth,
} from "@/lib/client";
import { EpisodeVideoUploader } from "./EpisodeVideoUploader";
import { EpisodeVideoVersionCard } from "./EpisodeVideoVersionCard";
import { HlsPreviewDialog } from "./HlsPreviewDialog";

const POLL_INTERVAL_MS = 5_000;

export interface EpisodeVideoTarget {
  episodeId: string;
  animeTitle?: string;
  episodeType: EpisodeType;
  episodeNumber: string;
  episodeTitle?: string | null;
}

export interface EpisodeVideosSheetProps {
  target: EpisodeVideoTarget | null;
  onClose: () => void;
}

type PendingConfirm =
  { kind: "clearActive" } | { kind: "delete"; videoId: string };

/** 跨页复用的单集视频上传与版本治理宽抽屉（挂载于分集管理页与全站视频转码页） */
export function EpisodeVideosSheet({
  target,
  onClose,
}: EpisodeVideosSheetProps) {
  const accountId = useAdminAuth((state) => state.account?.id ?? null);
  const [isUploading, setIsUploading] = useState(false);
  const [previewVersion, setPreviewVersion] =
    useState<AdminEpisodeVideoVersion | null>(null);
  const [pendingConfirm, setPendingConfirm] = useState<PendingConfirm | null>(
    null,
  );

  const episodeId = target?.episodeId ?? null;

  const versionsQuery = useQuery({
    queryKey: ["admin", "videos", "episode", episodeId],
    queryFn: () => adminEpisodeVideoApi.listEpisodeVideos(episodeId as string),
    enabled: Boolean(episodeId),
    staleTime: 0,
    refetchInterval(query) {
      const list = query.state.data;
      if (list?.some((item) => item.status === "PROCESSING")) {
        return POLL_INTERVAL_MS;
      }
      return false;
    },
  });

  const invalidateRelatedQueries = useCallback(() => {
    void adminQueryClient.invalidateQueries({ queryKey: ["admin", "videos"] });
    void adminQueryClient.invalidateQueries({
      queryKey: ["admin", "episodes"],
    });
  }, []);

  const retryMutation = useMutation({
    mutationFn: (videoId: string) =>
      adminEpisodeVideoApi.retryEpisodeVideo(episodeId as string, videoId),
    async onSuccess() {
      toast.success("已提交重新转码");
      await adminQueryClient.invalidateQueries({
        queryKey: ["admin", "videos", "episode", episodeId],
      });
      invalidateRelatedQueries();
    },
  });

  const activateMutation = useMutation({
    mutationFn: (videoId: string) =>
      adminEpisodeVideoApi.activateEpisodeVideo(episodeId as string, videoId),
    onSuccess() {
      toast.success("已切换为当前生效播放源");
      invalidateRelatedQueries();
    },
  });

  const clearActiveMutation = useMutation({
    mutationFn: () =>
      adminEpisodeVideoApi.clearActiveEpisodeVideo(episodeId as string),
    onSuccess() {
      setPendingConfirm(null);
      toast.success("已解绑当前生效播放源");
      invalidateRelatedQueries();
    },
  });

  const deleteMutation = useMutation({
    mutationFn: (videoId: string) =>
      adminEpisodeVideoApi.deleteEpisodeVideo(episodeId as string, videoId),
    onSuccess() {
      setPendingConfirm(null);
      toast.success("已废弃该视频版本并触发异步清理");
      invalidateRelatedQueries();
    },
  });

  const versions = versionsQuery.data ?? [];
  const hasProcessingVideo = versions.some(
    (item) => item.status === "PROCESSING",
  );
  const hasActiveVideo = versions.some((item) => item.active);
  const isMutating =
    retryMutation.isPending ||
    activateMutation.isPending ||
    clearActiveMutation.isPending ||
    deleteMutation.isPending;

  const episodeLabel = target
    ? `${EPISODE_TYPE_LABELS[target.episodeType]} 第 ${target.episodeNumber} 集`
    : "";

  const handleOpenChange = (open: boolean) => {
    if (!open) {
      if (isUploading) {
        toast.warning("视频正在上传中，请先暂停或取消上传后再关闭抽屉");
        return;
      }
      setPreviewVersion(null);
      setPendingConfirm(null);
      onClose();
    }
  };

  return (
    <>
      <Sheet open={Boolean(target)} onOpenChange={handleOpenChange}>
        <SheetContent className="w-full overflow-y-auto sm:max-w-2xl">
          <SheetHeader>
            <div className="flex flex-wrap items-center gap-2 pr-8">
              <SheetTitle>分集视频与转码版本</SheetTitle>
              {target && (
                <Badge variant="secondary" className="font-mono text-xs">
                  {episodeLabel}
                </Badge>
              )}
            </div>
            <SheetDescription>
              {target
                ? [target.animeTitle, target.episodeTitle || "未设标题"]
                    .filter(Boolean)
                    .join(" · ")
                : "管理该分片的原片上传、转码任务与历史回滚版本"}
            </SheetDescription>
          </SheetHeader>

          {target && (
            <div className="mt-2 space-y-6 px-4 pb-6">
              <EpisodeVideoUploader
                key={`${accountId ?? "anon"}:${target.episodeId}`}
                episodeId={target.episodeId}
                hasProcessingVideo={hasProcessingVideo}
                hasActiveVideo={hasActiveVideo}
                startDisabled={
                  !versionsQuery.isSuccess || retryMutation.isPending
                }
                onUploadingChange={setIsUploading}
                onTranscodeStarted={invalidateRelatedQueries}
              />

              <div className="space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <h3 className="text-sm font-medium text-foreground">
                      视频版本记录
                    </h3>
                    {versionsQuery.isSuccess && (
                      <Badge
                        variant="secondary"
                        className="font-mono text-[11px]"
                      >
                        {versions.length} 条
                      </Badge>
                    )}
                    {hasProcessingVideo && (
                      <span className="text-xs text-muted-foreground">
                        每 5 秒自动刷新
                      </span>
                    )}
                  </div>
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    className="h-7 px-2 text-xs"
                    disabled={versionsQuery.isFetching}
                    onClick={() => void versionsQuery.refetch()}
                  >
                    <RefreshCw
                      className={`mr-1 size-3.5 ${versionsQuery.isFetching ? "animate-spin" : ""}`}
                    />
                    刷新
                  </Button>
                </div>

                {versionsQuery.isLoading ? (
                  <div className="space-y-3">
                    <Skeleton className="h-28 w-full rounded-xl" />
                    <Skeleton className="h-28 w-full rounded-xl" />
                  </div>
                ) : versionsQuery.isError ? (
                  <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-destructive/30 bg-destructive/5 p-4 text-sm">
                    <div className="flex items-center gap-2 text-destructive">
                      <AlertCircle className="size-4 shrink-0" />
                      <span>
                        {getErrorMessage(
                          versionsQuery.error,
                          "加载分集视频版本失败",
                        )}
                      </span>
                    </div>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => void versionsQuery.refetch()}
                    >
                      重试
                    </Button>
                  </div>
                ) : versions.length === 0 ? (
                  <div className="flex flex-col items-center justify-center gap-2 rounded-xl border border-dashed border-border/75 py-10 text-center text-muted-foreground">
                    <Film className="size-7 opacity-60" />
                    <p className="text-sm">该分集暂未上传视频版本</p>
                    <p className="text-xs">
                      在上方选择视频文件上传，转码完成后自动生效为播放源
                    </p>
                  </div>
                ) : (
                  <div className="space-y-3">
                    {versions.map((version) => (
                      <EpisodeVideoVersionCard
                        key={version.id}
                        version={version}
                        hasProcessingVideo={hasProcessingVideo}
                        isUploading={isUploading}
                        mutating={isMutating}
                        onPreview={setPreviewVersion}
                        onRetry={(item) => retryMutation.mutate(item.id)}
                        onActivate={(item) => activateMutation.mutate(item.id)}
                        onClearActive={() =>
                          setPendingConfirm({ kind: "clearActive" })
                        }
                        onDelete={(item) =>
                          setPendingConfirm({
                            kind: "delete",
                            videoId: item.id,
                          })
                        }
                      />
                    ))}
                  </div>
                )}
              </div>
            </div>
          )}
        </SheetContent>
      </Sheet>

      <HlsPreviewDialog
        key={previewVersion?.id ?? "closed"}
        version={previewVersion}
        episodeLabel={episodeLabel}
        onClose={() => setPreviewVersion(null)}
      />

      <ConfirmDialog
        open={Boolean(pendingConfirm)}
        onOpenChange={(open) => {
          if (!open) setPendingConfirm(null);
        }}
        title={
          pendingConfirm?.kind === "clearActive"
            ? "解绑当前生效播放源？"
            : "废弃并清理该视频版本？"
        }
        description={
          pendingConfirm?.kind === "clearActive"
            ? "解绑后 C 端将暂时无法播放该分集；原生效版本会保留在冷却期内，可随时重新设为生效。"
            : "废弃后将触发后台异步清理该版本的原片与公开桶 HLS 文件，操作不可撤销。"
        }
        confirmLabel={
          pendingConfirm?.kind === "clearActive" ? "确认解绑" : "确认废弃"
        }
        variant={pendingConfirm?.kind === "delete" ? "destructive" : "default"}
        submitting={clearActiveMutation.isPending || deleteMutation.isPending}
        onConfirm={() => {
          if (!pendingConfirm) return;
          if (pendingConfirm.kind === "clearActive") {
            clearActiveMutation.mutate();
          } else {
            deleteMutation.mutate(pendingConfirm.videoId);
          }
        }}
      />
    </>
  );
}
