import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AnimeExternalMapping,
  API_CODES,
  type ExternalAnimeCandidate,
  formatDateTime,
  getErrorMessage,
  isApiError,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { Switch } from "@yozora/ui/components/switch";
import {
  AlertCircle,
  ExternalLink,
  Link2,
  Link2Off,
  Loader2,
  Pencil,
} from "lucide-react";
import { motion } from "motion/react";
import { type FormEvent, useEffect, useRef, useState } from "react";
import { useOutletContext } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import type { AnimeWorkspaceContext } from "@/features/animes/AnimeWorkspaceLayout";
import {
  adminAnimeSyncApi,
  adminAuthStore,
  adminQueryClient,
} from "@/lib/client";
import { BangumiQuickPicker } from "./components/BangumiQuickPicker";
import { ManualSyncCard } from "./components/ManualSyncCard";
import { ExternalSourceBadge, SyncStatusBadge } from "./components/SyncBadges";

/** 番剧工作区「外源同步」Tab：管理外源映射、自动追更开关与手动增量同步 */
export function AnimeExternalSyncPage() {
  const { anime } = useOutletContext<AnimeWorkspaceContext>();
  const [editing, setEditing] = useState(false);
  const [externalId, setExternalId] = useState("");
  const [externalUrl, setExternalUrl] = useState("");
  const [autoSyncEnabled, setAutoSyncEnabled] = useState(true);
  const [unbindOpen, setUnbindOpen] = useState(false);
  const [manualSyncing, setManualSyncing] = useState(false);

  const activeAnimeIdRef = useRef(anime.id);
  activeAnimeIdRef.current = anime.id;
  const autoFilledUrlRef = useRef<string | null>(null);

  useEffect(() => {
    void anime.id;
    setEditing(false);
    setExternalId("");
    setExternalUrl("");
    setAutoSyncEnabled(true);
    setUnbindOpen(false);
    setManualSyncing(false);
    autoFilledUrlRef.current = null;
  }, [anime.id]);

  const mappingQuery = useQuery<AnimeExternalMapping | null>({
    queryKey: ["admin", "anime-sync", "mapping", anime.id, "BANGUMI"],
    queryFn: async () => {
      try {
        return await adminAnimeSyncApi.getMapping(anime.id, "BANGUMI");
      } catch (error) {
        if (
          isApiError(error) &&
          error.code === API_CODES.EXTERNAL_MAPPING_NOT_FOUND
        ) {
          return null;
        }
        throw error;
      }
    },
    staleTime: 0,
    refetchOnMount: "always",
  });

  const saveMutation = useMutation({
    mutationFn: async (input: {
      targetAnimeId: string;
      externalId: string;
      externalUrl?: string | null;
      autoSyncEnabled: boolean;
      toastText: string;
      epoch: number;
    }) => {
      const saved = await adminAnimeSyncApi.saveMapping(input.targetAnimeId, {
        externalId: input.externalId,
        externalUrl: input.externalUrl,
        autoSyncEnabled: input.autoSyncEnabled,
      });
      return { saved, ...input };
    },
    onSuccess({ saved, targetAnimeId, toastText, epoch }) {
      if (adminAuthStore.getState().sessionEpoch !== epoch) return;
      adminQueryClient.setQueryData(
        ["admin", "anime-sync", "mapping", targetAnimeId, "BANGUMI"],
        saved,
      );
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "anime-sync"],
      });
      if (activeAnimeIdRef.current === targetAnimeId) {
        setEditing(false);
      }
      toast.success(toastText);
    },
  });

  const autoSyncMutation = useMutation({
    mutationFn: async (input: {
      targetAnimeId: string;
      externalId: string;
      autoSyncEnabled: boolean;
      toastText: string;
      epoch: number;
    }) => {
      const saved = await adminAnimeSyncApi.updateAutoSync(
        input.targetAnimeId,
        {
          externalId: input.externalId,
          autoSyncEnabled: input.autoSyncEnabled,
        },
      );
      return { saved, ...input };
    },
    onSuccess({ saved, targetAnimeId, toastText, epoch }) {
      if (adminAuthStore.getState().sessionEpoch !== epoch) return;
      adminQueryClient.setQueryData(
        ["admin", "anime-sync", "mapping", targetAnimeId, "BANGUMI"],
        saved,
      );
      toast.success(toastText);
    },
    onError(error, variables) {
      if (adminAuthStore.getState().sessionEpoch !== variables.epoch) return;
      if (
        isApiError(error) &&
        error.code === API_CODES.EXTERNAL_MAPPING_NOT_FOUND
      ) {
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "anime-sync", "mapping", variables.targetAnimeId],
        });
      }
    },
  });

  const deleteMutation = useMutation({
    mutationFn: async (input: { targetAnimeId: string; epoch: number }) => {
      await adminAnimeSyncApi.deleteMapping(input.targetAnimeId, "BANGUMI");
      return input;
    },
    onSuccess({ targetAnimeId, epoch }) {
      if (adminAuthStore.getState().sessionEpoch !== epoch) return;
      adminQueryClient.setQueryData(
        ["admin", "anime-sync", "mapping", targetAnimeId, "BANGUMI"],
        null,
      );
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "anime-sync"],
      });
      if (activeAnimeIdRef.current === targetAnimeId) {
        setEditing(false);
        setUnbindOpen(false);
      }
      toast.success("已解除绑定");
    },
  });

  const mapping = mappingQuery.data;

  const openEditForm = (current: AnimeExternalMapping) => {
    setExternalId(current.externalId);
    setExternalUrl(current.externalUrl ?? "");
    autoFilledUrlRef.current = current.externalUrl ?? null;
    setAutoSyncEnabled(current.autoSyncEnabled);
    setEditing(true);
  };

  const handleQuickSelect = (candidate: ExternalAnimeCandidate) => {
    setExternalId(candidate.externalId);
    setExternalUrl(candidate.externalUrl ?? "");
    autoFilledUrlRef.current = candidate.externalUrl ?? null;
  };

  const handleExternalIdChange = (nextId: string) => {
    setExternalId(nextId);
    if (
      autoFilledUrlRef.current !== null &&
      externalUrl === autoFilledUrlRef.current
    ) {
      setExternalUrl("");
      autoFilledUrlRef.current = null;
    }
  };

  const handleSaveSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const cleanedId = externalId.trim();
    if (!cleanedId) {
      toast.error("请输入 Bangumi 条目 ID");
      return;
    }
    saveMutation.mutate({
      targetAnimeId: anime.id,
      externalId: cleanedId,
      externalUrl: externalUrl.trim() || null,
      autoSyncEnabled,
      toastText: mapping ? "映射已更新" : "绑定成功",
      epoch: adminAuthStore.getState().sessionEpoch,
    });
  };

  const handleToggleAutoSync = (checked: boolean) => {
    if (!mapping) return;
    autoSyncMutation.mutate({
      targetAnimeId: anime.id,
      externalId: mapping.externalId,
      autoSyncEnabled: checked,
      toastText: checked ? "已开启自动追更" : "已关闭自动追更",
      epoch: adminAuthStore.getState().sessionEpoch,
    });
  };

  if (mappingQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-44 rounded-2xl" />
        <Skeleton className="h-52 rounded-2xl" />
      </div>
    );
  }

  if (mappingQuery.isError) {
    return (
      <div className="yozora-surface flex items-center justify-between rounded-2xl p-6 text-sm text-muted-foreground">
        <span>{getErrorMessage(mappingQuery.error, "加载外源映射失败")}</span>
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => void mappingQuery.refetch()}
        >
          重试
        </Button>
      </div>
    );
  }

  const showForm = !mapping || editing;
  const mappingMutating =
    saveMutation.isPending ||
    autoSyncMutation.isPending ||
    deleteMutation.isPending;
  const isMutating = mappingMutating || manualSyncing;

  return (
    <div className="space-y-5">
      {mapping && !showForm && (
        <motion.section
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
          className="yozora-surface space-y-4 rounded-2xl p-5"
        >
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <h2 className="font-display text-base font-semibold">
                  外源映射
                </h2>
                <ExternalSourceBadge source={mapping.source} />
                <SyncStatusBadge status={mapping.lastSyncStatus} />
              </div>
              <div className="flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
                <span className="font-mono">#{mapping.externalId}</span>
                {mapping.externalUrl && (
                  <a
                    href={mapping.externalUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex items-center gap-1 text-primary hover:underline"
                  >
                    访问原条目
                    <ExternalLink className="size-3" />
                  </a>
                )}
              </div>
            </div>

            <div className="flex items-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isMutating}
                onClick={() => openEditForm(mapping)}
              >
                <Pencil className="mr-1.5 size-3.5" />
                更换映射
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isMutating}
                className="text-destructive hover:text-destructive"
                onClick={() => setUnbindOpen(true)}
              >
                <Link2Off className="mr-1.5 size-3.5" />
                解除绑定
              </Button>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-3">
            <div className="rounded-xl border border-border/70 bg-background/60 px-3.5 py-2.5">
              <div className="text-[11px] text-muted-foreground">最近同步</div>
              <div className="mt-0.5 text-sm font-medium tabular-nums">
                {formatDateTime(mapping.lastSyncedAt)}
              </div>
            </div>

            <div className="rounded-xl border border-border/70 bg-background/60 px-3.5 py-2.5">
              <div className="text-[11px] text-muted-foreground">绑定时间</div>
              <div className="mt-0.5 text-sm font-medium tabular-nums">
                {formatDateTime(mapping.createdAt)}
              </div>
            </div>

            <div className="flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3.5 py-2.5">
              <div>
                <Label
                  htmlFor="mapping-auto-sync"
                  className="cursor-pointer text-xs font-medium"
                >
                  每日自动追更
                </Label>
                <p className="text-[11px] text-muted-foreground">
                  仅对连载中番剧生效
                </p>
              </div>
              <Switch
                id="mapping-auto-sync"
                checked={mapping.autoSyncEnabled}
                disabled={isMutating}
                onCheckedChange={handleToggleAutoSync}
              />
            </div>
          </div>

          {mapping.lastSyncStatus === "FAILED" && mapping.lastSyncError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" />
              <AlertDescription>{mapping.lastSyncError}</AlertDescription>
            </Alert>
          )}
        </motion.section>
      )}

      {showForm && (
        <motion.section
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
          className="yozora-surface space-y-4 rounded-2xl p-5"
        >
          <div className="space-y-0.5">
            <h2 className="font-display text-base font-semibold">
              {mapping ? "更换 Bangumi 映射" : "绑定 Bangumi 映射"}
            </h2>
            <p className="text-xs text-muted-foreground">
              {mapping
                ? "更换外部 ID 会清空旧分集映射与上次同步状态"
                : "绑定后可手动同步元数据、分集，并开启每日自动追更"}
            </p>
          </div>

          <BangumiQuickPicker
            currentAnimeId={anime.id}
            defaultKeyword={anime.title}
            selectedExternalId={externalId}
            disabled={isMutating}
            onSelect={handleQuickSelect}
          />

          <form onSubmit={handleSaveSubmit} className="space-y-4">
            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="sync-external-id" className="text-xs">
                  Bangumi 条目 ID
                </Label>
                <Input
                  id="sync-external-id"
                  value={externalId}
                  disabled={isMutating}
                  maxLength={64}
                  placeholder="例如 400602"
                  className="font-mono"
                  onChange={(event) =>
                    handleExternalIdChange(event.target.value)
                  }
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="sync-external-url" className="text-xs">
                  外部链接（可选）
                </Label>
                <Input
                  id="sync-external-url"
                  value={externalUrl}
                  disabled={isMutating}
                  maxLength={512}
                  placeholder="留空自动生成 bgm.tv 链接"
                  onChange={(event) => setExternalUrl(event.target.value)}
                />
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <Switch
                  id="sync-form-auto"
                  checked={autoSyncEnabled}
                  disabled={isMutating}
                  onCheckedChange={setAutoSyncEnabled}
                />
                <Label
                  htmlFor="sync-form-auto"
                  className="cursor-pointer text-xs font-normal"
                >
                  开启每日自动追更
                </Label>
              </div>

              <div className="flex items-center gap-2">
                {mapping && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    disabled={isMutating}
                    onClick={() => setEditing(false)}
                  >
                    取消
                  </Button>
                )}
                <Button type="submit" size="sm" disabled={isMutating}>
                  {saveMutation.isPending ? (
                    <Loader2 className="mr-1.5 size-4 animate-spin" />
                  ) : (
                    <Link2 className="mr-1.5 size-4" />
                  )}
                  保存绑定
                </Button>
              </div>
            </div>
          </form>
        </motion.section>
      )}

      {mapping && !showForm && (
        <ManualSyncCard
          animeId={anime.id}
          disabled={mappingMutating}
          onSyncingChange={setManualSyncing}
        />
      )}

      <ConfirmDialog
        open={unbindOpen}
        onOpenChange={setUnbindOpen}
        title="确认解除外源绑定？"
        description="解除后将清空该番剧及分集的外源映射，不影响已入库的本地番剧、分集和视频。"
        confirmLabel="确认解除"
        variant="destructive"
        submitting={deleteMutation.isPending}
        onConfirm={() =>
          deleteMutation.mutate({
            targetAnimeId: anime.id,
            epoch: adminAuthStore.getState().sessionEpoch,
          })
        }
      />
    </div>
  );
}
