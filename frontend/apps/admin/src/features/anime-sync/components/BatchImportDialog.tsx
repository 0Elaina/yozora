import {
  type AnimeSyncResult,
  API_CODES,
  type ExternalAnimeCandidate,
  getErrorMessage,
  isApiError,
  type PublicCategory,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { cn } from "@yozora/ui/lib/utils";
import axios from "axios";
import {
  AlertTriangle,
  ArrowUpRight,
  CheckCircle2,
  Circle,
  Download,
  Loader2,
  RotateCcw,
  Square,
  XCircle,
} from "lucide-react";
import { motion } from "motion/react";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Link } from "react-router";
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

type BatchRowStatus =
  "pending" | "running" | "succeeded" | "skipped" | "failed";

interface BatchRow {
  candidate: ExternalAnimeCandidate;
  status: BatchRowStatus;
  result?: AnimeSyncResult;
  error?: string;
}

export interface BatchImportDialogProps {
  open: boolean;
  items: ExternalAnimeCandidate[];
  categories: PublicCategory[];
  onOpenChange: (open: boolean) => void;
  onImportedIds: (externalIds: string[]) => void;
}

/** 顺序批量导入弹窗：支持统一配置选项、实时进度、平滑停止及单条/批量重试 */
export function BatchImportDialog({
  open,
  items,
  categories,
  onOpenChange,
  onImportedIds,
}: BatchImportDialogProps) {
  const [options, setOptions] = useState<ImportOptionsValue>(
    DEFAULT_IMPORT_OPTIONS,
  );
  const [rows, setRows] = useState<BatchRow[]>([]);
  const [running, setRunning] = useState(false);
  const [stopping, setStopping] = useState(false);

  const abortRef = useRef<AbortController | null>(null);
  const stopRequestedRef = useRef(false);
  const runIdRef = useRef(0);
  const prevOpenRef = useRef(false);
  const rowsRef = useRef<BatchRow[]>(rows);
  rowsRef.current = rows;

  useEffect(() => {
    const justOpened = open && !prevOpenRef.current;
    prevOpenRef.current = open;
    if (!justOpened) return;
    setOptions(DEFAULT_IMPORT_OPTIONS);
    setRows(items.map((candidate) => ({ candidate, status: "pending" })));
    setRunning(false);
    setStopping(false);
    stopRequestedRef.current = false;
  }, [open, items]);

  useEffect(() => {
    return () => {
      runIdRef.current += 1;
      stopRequestedRef.current = true;
      abortRef.current?.abort();
    };
  }, []);

  const stats = useMemo(() => {
    let succeeded = 0;
    let skipped = 0;
    let failed = 0;
    let pending = 0;
    for (const row of rows) {
      if (row.status === "succeeded") succeeded += 1;
      else if (row.status === "skipped") skipped += 1;
      else if (row.status === "failed") failed += 1;
      else if (row.status === "pending") pending += 1;
    }
    const processed = succeeded + skipped + failed;
    const percent =
      rows.length > 0 ? Math.round((processed / rows.length) * 100) : 0;
    return { succeeded, skipped, failed, pending, processed, percent };
  }, [rows]);

  const executeTargets = useCallback(
    async (targetIds: string[]) => {
      if (targetIds.length === 0) return;

      const currentRunId = runIdRef.current + 1;
      runIdRef.current = currentRunId;
      const startEpoch = adminAuthStore.getState().sessionEpoch;
      stopRequestedRef.current = false;
      setRunning(true);
      setStopping(false);

      const targetIdSet = new Set(targetIds);
      const currentOptions = { ...options };
      const importedIds: string[] = [];
      let stateMutated = false;

      setRows((prev) =>
        prev.map((row) =>
          targetIdSet.has(row.candidate.externalId)
            ? {
                ...row,
                status: "pending",
                error: undefined,
              }
            : row,
        ),
      );

      for (const externalId of targetIds) {
        if (
          stopRequestedRef.current ||
          runIdRef.current !== currentRunId ||
          adminAuthStore.getState().sessionEpoch !== startEpoch
        ) {
          break;
        }

        const controller = new AbortController();
        abortRef.current = controller;

        setRows((prev) =>
          prev.map((row) =>
            row.candidate.externalId === externalId
              ? { ...row, status: "running", error: undefined }
              : row,
          ),
        );

        try {
          const result = await adminAnimeSyncApi.importAnime(
            {
              externalId,
              categoryId: currentOptions.categoryId,
              syncEpisodes: currentOptions.syncEpisodes,
              autoCreateTags: currentOptions.autoCreateTags,
              autoSyncEnabled: currentOptions.autoSyncEnabled,
            },
            controller.signal,
          );

          if (
            runIdRef.current !== currentRunId ||
            adminAuthStore.getState().sessionEpoch !== startEpoch
          ) {
            return;
          }

          importedIds.push(externalId);
          stateMutated = true;
          setRows((prev) =>
            prev.map((row) =>
              row.candidate.externalId === externalId
                ? { ...row, status: "succeeded", result, error: undefined }
                : row,
            ),
          );
        } catch (err) {
          if (
            runIdRef.current !== currentRunId ||
            adminAuthStore.getState().sessionEpoch !== startEpoch
          ) {
            return;
          }

          if (axios.isCancel(err)) {
            break;
          }

          if (
            isApiError(err) &&
            err.code === API_CODES.EXTERNAL_ANIME_ALREADY_IMPORTED
          ) {
            importedIds.push(externalId);
            stateMutated = true;
            setRows((prev) =>
              prev.map((row) =>
                row.candidate.externalId === externalId
                  ? { ...row, status: "skipped", error: "该番剧已导入" }
                  : row,
              ),
            );
          } else {
            const message = getErrorMessage(err, "导入失败");
            setRows((prev) =>
              prev.map((row) =>
                row.candidate.externalId === externalId
                  ? { ...row, status: "failed", error: message }
                  : row,
              ),
            );
          }
        } finally {
          if (abortRef.current === controller) {
            abortRef.current = null;
          }
        }
      }

      if (
        runIdRef.current === currentRunId &&
        adminAuthStore.getState().sessionEpoch === startEpoch
      ) {
        setRunning(false);
        setStopping(false);
        if (importedIds.length > 0) {
          onImportedIds(importedIds);
        }
        if (stateMutated) {
          void adminQueryClient.invalidateQueries({
            queryKey: ["admin", "anime-sync"],
          });
          void adminQueryClient.invalidateQueries({
            queryKey: ["admin", "animes"],
          });
        }
        if (currentOptions.autoCreateTags) {
          void adminQueryClient.invalidateQueries({
            queryKey: ["admin", "tags"],
          });
        }
      }
    },
    [onImportedIds, options],
  );

  const handleStop = () => {
    stopRequestedRef.current = true;
    setStopping(true);
  };

  const handleRunPending = () => {
    const ids = rowsRef.current
      .filter((row) => row.status === "pending")
      .map((row) => row.candidate.externalId);
    void executeTargets(ids);
  };

  const handleRetryFailed = () => {
    const ids = rowsRef.current
      .filter((row) => row.status === "failed")
      .map((row) => row.candidate.externalId);
    void executeTargets(ids);
  };

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && running) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent
        className="flex max-h-[86vh] flex-col gap-0 overflow-hidden p-0 sm:max-w-2xl"
        onInteractOutside={(event) => {
          if (running) event.preventDefault();
        }}
        onEscapeKeyDown={(event) => {
          if (running) event.preventDefault();
        }}
      >
        <DialogHeader className="border-b border-border/70 px-6 py-4 text-left">
          <DialogTitle className="font-display text-lg">批量导入</DialogTitle>
          <DialogDescription>
            共 {rows.length} 部番剧，将按顺序逐条导入为草稿
          </DialogDescription>
        </DialogHeader>

        <div className="flex-1 space-y-4 overflow-y-auto px-6 py-4">
          <div className="yozora-surface rounded-xl p-4">
            <ImportOptionsFields
              idPrefix="batch-import"
              value={options}
              onChange={setOptions}
              categories={categories}
              disabled={running}
            />
          </div>

          <div className="space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
              <div className="flex items-center gap-3 tabular-nums">
                <span className="font-medium text-foreground">
                  进度 {stats.processed} / {rows.length}
                </span>
                {stats.succeeded > 0 && (
                  <span className="text-primary">成功 {stats.succeeded}</span>
                )}
                {stats.skipped > 0 && (
                  <span className="text-muted-foreground">
                    已存在 {stats.skipped}
                  </span>
                )}
                {stats.failed > 0 && (
                  <span className="text-destructive">失败 {stats.failed}</span>
                )}
              </div>
              <span className="text-muted-foreground tabular-nums">
                {stats.percent}%
              </span>
            </div>
            <div className="h-1.5 overflow-hidden rounded-full bg-muted">
              <motion.div
                className="h-full rounded-full bg-primary"
                initial={false}
                animate={{ width: `${stats.percent}%` }}
                transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
              />
            </div>
          </div>

          <div className="divide-y divide-border/60 rounded-xl border border-border/70">
            {rows.map((row) => (
              <div
                key={row.candidate.externalId}
                className={cn(
                  "flex items-center gap-3 px-3.5 py-2.5 transition-colors",
                  row.status === "running" && "bg-primary/5",
                )}
              >
                <ExternalCover
                  src={row.candidate.coverUrl}
                  alt={row.candidate.title}
                  className="h-12 w-9 shrink-0 rounded-md"
                />

                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-2">
                    <p className="truncate text-sm font-medium">
                      {row.candidate.title}
                    </p>
                    <span className="shrink-0 font-mono text-[11px] text-muted-foreground">
                      #{row.candidate.externalId}
                    </span>
                  </div>

                  {row.status === "succeeded" && row.result && (
                    <div className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-muted-foreground tabular-nums">
                      <span>新增分集 {row.result.episodesAdded}</span>
                      {row.result.warning && (
                        <span className="inline-flex items-center gap-1 text-primary">
                          <AlertTriangle className="size-3" />
                          {row.result.warning}
                        </span>
                      )}
                    </div>
                  )}

                  {(row.status === "failed" || row.status === "skipped") &&
                    row.error && (
                      <p
                        className={cn(
                          "mt-0.5 truncate text-xs",
                          row.status === "failed"
                            ? "text-destructive"
                            : "text-muted-foreground",
                        )}
                      >
                        {row.error}
                      </p>
                    )}
                </div>

                <div className="flex shrink-0 items-center gap-2">
                  {row.status === "succeeded" && row.result && !running && (
                    <Button
                      variant="ghost"
                      size="sm"
                      className="h-7 px-2 text-xs"
                      asChild
                    >
                      <Link to={`/animes/${row.result.animeId}`}>
                        查看
                        <ArrowUpRight className="ml-0.5 size-3" />
                      </Link>
                    </Button>
                  )}

                  {row.status === "failed" && !running && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="h-7 px-2 text-xs"
                      onClick={() =>
                        void executeTargets([row.candidate.externalId])
                      }
                    >
                      <RotateCcw className="mr-1 size-3" />
                      重试
                    </Button>
                  )}

                  {row.status === "pending" && (
                    <Circle className="size-4 text-muted-foreground/50" />
                  )}
                  {row.status === "running" && (
                    <Loader2 className="size-4 animate-spin text-primary" />
                  )}
                  {row.status === "succeeded" && (
                    <CheckCircle2 className="size-4 text-primary" />
                  )}
                  {row.status === "skipped" && (
                    <Badge variant="secondary" className="text-[11px]">
                      已存在
                    </Badge>
                  )}
                  {row.status === "failed" && (
                    <XCircle className="size-4 text-destructive" />
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>

        <DialogFooter className="border-t border-border/70 px-6 py-3.5 sm:justify-between">
          <div className="flex items-center gap-2">
            {running && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={stopping}
                onClick={handleStop}
              >
                <Square className="mr-1.5 size-3.5" />
                {stopping ? "正在等待当前项完成" : "完成当前项后停止"}
              </Button>
            )}
            {!running && stats.failed > 0 && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleRetryFailed}
              >
                <RotateCcw className="mr-1.5 size-3.5" />
                重试全部失败项 ({stats.failed})
              </Button>
            )}
          </div>

          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={running}
              onClick={() => onOpenChange(false)}
            >
              关闭
            </Button>
            {!running && stats.pending > 0 && (
              <Button type="button" size="sm" onClick={handleRunPending}>
                <Download className="mr-1.5 size-3.5" />
                {stats.processed > 0
                  ? `继续导入 (${stats.pending})`
                  : "开始导入"}
              </Button>
            )}
          </div>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
