import { useMutation, useQuery } from "@tanstack/react-query";
import {
  ANIME_REGION_LABELS,
  ANIME_SEASON_LABELS,
  type AnimeSyncResult,
  API_CODES,
  BROADCAST_WEEKDAY_LABELS,
  EPISODE_TYPE_LABELS,
  getErrorMessage,
  isApiError,
  type PublicCategory,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Separator } from "@yozora/ui/components/separator";
import {
  Sheet,
  SheetContent,
  SheetDescription,
  SheetHeader,
  SheetTitle,
} from "@yozora/ui/components/sheet";
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  AlertCircle,
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Download,
  ExternalLink,
  Loader2,
} from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router";
import { toast } from "sonner";
import { BroadcastStatusBadge } from "@/features/animes/components/AnimeBadges";
import {
  adminAnimeSyncApi,
  adminAuthStore,
  adminQueryClient,
} from "@/lib/client";
import { ExternalCover } from "./ExternalCover";
import {
  DEFAULT_IMPORT_OPTIONS,
  ImportOptionsFields,
  type ImportOptionsValue,
} from "./ImportOptionsFields";
import { ExternalSourceBadge, ImportStatusBadge } from "./SyncBadges";

export interface ExternalAnimePreviewSheetProps {
  externalId: string | null;
  categories: PublicCategory[];
  onClose: () => void;
  onImported?: (result: AnimeSyncResult) => void;
}

/** 外部番剧详情预览与单部导入抽屉 */
export function ExternalAnimePreviewSheet({
  externalId,
  categories,
  onClose,
  onImported,
}: ExternalAnimePreviewSheetProps) {
  const [options, setOptions] = useState<ImportOptionsValue>(
    DEFAULT_IMPORT_OPTIONS,
  );
  const [importResult, setImportResult] = useState<AnimeSyncResult | null>(
    null,
  );
  const activeExternalIdRef = useRef<string | null>(externalId);
  activeExternalIdRef.current = externalId;

  useEffect(() => {
    void externalId;
    setOptions(DEFAULT_IMPORT_OPTIONS);
    setImportResult(null);
  }, [externalId]);

  const previewQuery = useQuery({
    queryKey: ["admin", "anime-sync", "preview", "BANGUMI", externalId],
    queryFn: ({ signal }) =>
      adminAnimeSyncApi.preview(externalId as string, "BANGUMI", signal),
    enabled: Boolean(externalId),
    staleTime: 60_000,
  });

  const importMutation = useMutation({
    mutationFn: async (input: {
      targetId: string;
      opts: ImportOptionsValue;
      epoch: number;
    }) => {
      const result = await adminAnimeSyncApi.importAnime({
        externalId: input.targetId,
        categoryId: input.opts.categoryId,
        syncEpisodes: input.opts.syncEpisodes,
        autoCreateTags: input.opts.autoCreateTags,
        autoSyncEnabled: input.opts.autoSyncEnabled,
      });
      return { result, targetId: input.targetId, epoch: input.epoch };
    },
    onSuccess({ result, targetId, epoch }) {
      if (adminAuthStore.getState().sessionEpoch !== epoch) return;
      if (activeExternalIdRef.current === targetId) {
        setImportResult(result);
      }
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "anime-sync"],
      });
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
      onImported?.(result);
      toast.success(result.created ? "已导入为草稿" : "番剧已存在");
    },
    onError(error, variables) {
      if (adminAuthStore.getState().sessionEpoch !== variables.epoch) return;
      if (
        isApiError(error) &&
        error.code === API_CODES.EXTERNAL_ANIME_ALREADY_IMPORTED
      ) {
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "anime-sync"],
        });
      }
    },
    onSettled(_data, _error, variables) {
      if (adminAuthStore.getState().sessionEpoch !== variables.epoch) return;
      if (variables.opts.autoCreateTags) {
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "tags"],
        });
      }
    },
  });

  const preview = previewQuery.data;
  const localAnimeId = importResult?.animeId ?? preview?.localAnimeId ?? null;
  const isImported = Boolean(localAnimeId || preview?.imported);
  const matchedTagSet = new Set(preview?.matchedLocalTags ?? []);

  return (
    <Sheet
      open={Boolean(externalId)}
      onOpenChange={(open) => {
        if (!open && !importMutation.isPending) {
          onClose();
        }
      }}
    >
      <SheetContent
        side="right"
        className="flex w-full flex-col gap-0 overflow-hidden p-0 sm:max-w-2xl"
      >
        <SheetHeader className="border-b border-border/70 px-6 py-4 text-left">
          <div className="flex flex-wrap items-center gap-2 pr-8">
            <SheetTitle className="font-display text-lg">番剧预览</SheetTitle>
            {preview && (
              <>
                <ExternalSourceBadge source={preview.source} />
                <ImportStatusBadge imported={isImported} />
              </>
            )}
          </div>
          <SheetDescription className="font-mono text-xs">
            {externalId ? `Bangumi #${externalId}` : ""}
          </SheetDescription>
        </SheetHeader>

        <div className="flex-1 space-y-5 overflow-y-auto px-6 py-5">
          {previewQuery.isLoading && (
            <div className="space-y-4">
              <div className="flex gap-4">
                <Skeleton className="h-44 w-32 shrink-0 rounded-lg" />
                <div className="flex-1 space-y-2.5">
                  <Skeleton className="h-6 w-3/4" />
                  <Skeleton className="h-4 w-1/2" />
                  <Skeleton className="h-4 w-2/3" />
                  <Skeleton className="h-16 w-full" />
                </div>
              </div>
              <Skeleton className="h-28 w-full rounded-xl" />
              <Skeleton className="h-40 w-full rounded-xl" />
            </div>
          )}

          {previewQuery.isError && (
            <Alert variant="destructive" className="items-center">
              <AlertCircle className="size-4" />
              <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                <span>{getErrorMessage(previewQuery.error, "加载失败")}</span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => void previewQuery.refetch()}
                >
                  重试
                </Button>
              </AlertDescription>
            </Alert>
          )}

          {preview && (
            <motion.div
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
              className="space-y-5"
            >
              <div className="flex flex-col gap-4 sm:flex-row">
                <ExternalCover
                  src={preview.coverUrl}
                  alt={preview.title}
                  className="h-46 w-32 shrink-0"
                />
                <div className="min-w-0 flex-1 space-y-2.5">
                  <div>
                    <h3 className="font-display text-lg font-semibold leading-snug">
                      {preview.title}
                    </h3>
                    {preview.originalTitle && (
                      <p className="mt-0.5 text-xs text-muted-foreground">
                        {preview.originalTitle}
                      </p>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-1.5">
                    <BroadcastStatusBadge status={preview.broadcastStatus} />
                    {preview.platform && (
                      <Badge variant="secondary">{preview.platform}</Badge>
                    )}
                    {preview.region && (
                      <Badge variant="outline">
                        {ANIME_REGION_LABELS[preview.region]}
                      </Badge>
                    )}
                    {preview.releaseYear && (
                      <Badge variant="outline" className="tabular-nums">
                        {preview.releaseYear}
                        {preview.releaseSeason
                          ? ` ${ANIME_SEASON_LABELS[preview.releaseSeason]}`
                          : ""}
                      </Badge>
                    )}
                    {preview.broadcastWeekday && (
                      <Badge variant="outline">
                        {BROADCAST_WEEKDAY_LABELS[preview.broadcastWeekday]}
                      </Badge>
                    )}
                    {preview.totalEpisodes !== null && (
                      <Badge variant="outline" className="tabular-nums">
                        共 {preview.totalEpisodes} 话
                      </Badge>
                    )}
                  </div>

                  <dl className="grid grid-cols-2 gap-x-4 gap-y-1 text-xs">
                    {preview.studio && (
                      <div className="col-span-2 flex gap-2">
                        <dt className="shrink-0 text-muted-foreground">制作</dt>
                        <dd className="truncate">{preview.studio}</dd>
                      </div>
                    )}
                    {preview.releaseDate && (
                      <div className="flex gap-2">
                        <dt className="shrink-0 text-muted-foreground">首播</dt>
                        <dd className="tabular-nums">{preview.releaseDate}</dd>
                      </div>
                    )}
                    {preview.externalUrl && (
                      <div className="flex items-center gap-1">
                        <a
                          href={preview.externalUrl}
                          target="_blank"
                          rel="noreferrer"
                          className="inline-flex items-center gap-1 text-primary hover:underline"
                        >
                          查看原条目
                          <ExternalLink className="size-3" />
                        </a>
                      </div>
                    )}
                  </dl>
                </div>
              </div>

              {preview.summary && (
                <p className="text-sm leading-relaxed text-muted-foreground">
                  {preview.summary}
                </p>
              )}

              {preview.externalTags.length > 0 && (
                <div className="space-y-2">
                  <div className="flex items-center justify-between text-xs text-muted-foreground">
                    <span>标签</span>
                    <span className="tabular-nums">
                      命中本地 {preview.matchedLocalTags.length} /{" "}
                      {preview.externalTags.length}
                    </span>
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {preview.externalTags.map((tag) => {
                      const matched = matchedTagSet.has(tag);
                      return (
                        <Badge
                          key={tag}
                          variant="outline"
                          className={
                            matched
                              ? "border-primary/40 bg-primary/10 text-primary"
                              : "text-muted-foreground"
                          }
                        >
                          {tag}
                        </Badge>
                      );
                    })}
                  </div>
                </div>
              )}

              <Separator />

              {importResult && (
                <motion.div
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
                  className="yozora-surface space-y-2.5 rounded-xl p-4"
                >
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2 text-sm font-medium">
                      <CheckCircle2 className="size-4 text-primary" />
                      <span>
                        {importResult.created
                          ? "已导入为草稿"
                          : "已关联本地番剧"}
                      </span>
                    </div>
                    <Button size="sm" variant="outline" asChild>
                      <Link to={`/animes/${importResult.animeId}`}>
                        查看番剧
                        <ArrowUpRight className="ml-1 size-3.5" />
                      </Link>
                    </Button>
                  </div>
                  <p className="text-xs text-muted-foreground tabular-nums">
                    新增分集 {importResult.episodesAdded} · 更新分集{" "}
                    {importResult.episodesUpdated} · 封面
                    {importResult.coverImported ? "已同步" : "未同步"}
                  </p>
                  {importResult.warning && (
                    <div className="flex items-start gap-2 rounded-lg border border-border/70 bg-muted/40 px-3 py-2 text-xs text-muted-foreground">
                      <AlertTriangle className="mt-0.5 size-3.5 shrink-0 text-primary" />
                      <span>{importResult.warning}</span>
                    </div>
                  )}
                </motion.div>
              )}

              {isImported && !importResult && localAnimeId && (
                <div className="yozora-surface flex flex-wrap items-center justify-between gap-3 rounded-xl p-4">
                  <span className="text-sm text-muted-foreground">
                    该番剧已导入本站
                  </span>
                  <div className="flex items-center gap-2">
                    <Button size="sm" variant="outline" asChild>
                      <Link to={`/animes/${localAnimeId}/sync`}>外源同步</Link>
                    </Button>
                    <Button size="sm" asChild>
                      <Link to={`/animes/${localAnimeId}`}>
                        进入番剧
                        <ArrowUpRight className="ml-1 size-3.5" />
                      </Link>
                    </Button>
                  </div>
                </div>
              )}

              {!isImported && (
                <div className="yozora-surface space-y-4 rounded-xl p-4">
                  <ImportOptionsFields
                    idPrefix="preview-import"
                    value={options}
                    onChange={setOptions}
                    categories={categories}
                    suggestedCategoryCode={preview.suggestedCategoryCode}
                    disabled={importMutation.isPending}
                  />
                  <div className="flex justify-end">
                    <Button
                      type="button"
                      disabled={importMutation.isPending || !externalId}
                      onClick={() => {
                        if (!externalId) return;
                        importMutation.mutate({
                          targetId: externalId,
                          opts: options,
                          epoch: adminAuthStore.getState().sessionEpoch,
                        });
                      }}
                    >
                      {importMutation.isPending ? (
                        <Loader2 className="mr-1.5 size-4 animate-spin" />
                      ) : (
                        <Download className="mr-1.5 size-4" />
                      )}
                      {importMutation.isPending ? "导入中" : "导入为草稿"}
                    </Button>
                  </div>
                </div>
              )}

              <div className="space-y-2.5">
                <div className="flex items-center justify-between">
                  <h4 className="text-sm font-medium">分集列表</h4>
                  <span className="text-xs text-muted-foreground tabular-nums">
                    共 {preview.episodeCount} 集
                  </span>
                </div>
                {preview.episodes.length === 0 ? (
                  <p className="rounded-xl border border-dashed border-border/80 py-6 text-center text-xs text-muted-foreground">
                    暂无分集数据
                  </p>
                ) : (
                  <div className="divide-y divide-border/60 rounded-xl border border-border/70">
                    {preview.episodes.map((ep) => (
                      <div
                        key={ep.externalEpisodeId}
                        className="flex items-center justify-between gap-3 px-3.5 py-2.5 text-xs"
                      >
                        <div className="flex min-w-0 items-center gap-2.5">
                          <Badge
                            variant="secondary"
                            className="shrink-0 font-mono text-[11px]"
                          >
                            {EPISODE_TYPE_LABELS[ep.episodeType]}{" "}
                            {ep.episodeNumber}
                          </Badge>
                          <div className="min-w-0">
                            <p className="truncate font-medium text-foreground">
                              {ep.title || ep.originalTitle || "未命名"}
                            </p>
                            {ep.title &&
                              ep.originalTitle &&
                              ep.originalTitle !== ep.title && (
                                <p className="truncate text-[11px] text-muted-foreground">
                                  {ep.originalTitle}
                                </p>
                              )}
                          </div>
                        </div>
                        {ep.airDate && (
                          <span className="shrink-0 text-muted-foreground tabular-nums">
                            {ep.airDate}
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </motion.div>
          )}
        </div>
      </SheetContent>
    </Sheet>
  );
}
