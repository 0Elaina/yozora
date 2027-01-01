import { useMutation, useQueryClient } from "@tanstack/react-query";
import type {
  AnimeInteractionOverview,
  PublicDanmakuItem,
} from "@yozora/shared";
import { useCallback } from "react";
import { toast } from "sonner";
import { webDanmakuApi } from "@/lib/client";
import { insertDanmakuSorted } from "./danmaku-mapper";

interface DeleteDanmakuVars {
  danmakuId: string;
  episodeId: string;
  animeId: string;
  bucket: string;
}

/** 播放页弹幕发送回写、跨会话重拉与本人弹幕删除的缓存同步 Hook */
export function useEpisodeDanmakuCache(
  animeId: string | undefined,
  accountId: string | null,
) {
  const queryClient = useQueryClient();

  const onDanmakuSent = useCallback(
    (
      targetEpisodeId: string,
      created: PublicDanmakuItem,
      senderAccountId: string,
    ) => {
      queryClient.setQueryData<PublicDanmakuItem[]>(
        ["web", "danmakus", targetEpisodeId, senderAccountId],
        (prev) => insertDanmakuSorted(prev ?? [], created),
      );
      if (animeId) {
        queryClient.setQueryData<AnimeInteractionOverview>(
          ["web", "interaction", "overview", animeId, senderAccountId],
          (prev) =>
            prev ? { ...prev, danmakuCount: prev.danmakuCount + 1 } : prev,
        );
      }
    },
    [animeId, queryClient],
  );

  const onDanmakuSessionMismatch = useCallback(
    (targetEpisodeId: string) => {
      void queryClient.invalidateQueries({
        queryKey: ["web", "danmakus", targetEpisodeId],
      });
      if (animeId) {
        void queryClient.invalidateQueries({
          queryKey: ["web", "interaction", "overview", animeId],
        });
      }
    },
    [animeId, queryClient],
  );

  const deleteMutation = useMutation({
    mutationFn: (vars: DeleteDanmakuVars) =>
      webDanmakuApi.deleteDanmaku(vars.danmakuId),
    onSuccess(_data, vars) {
      toast.success("已删除弹幕");
      queryClient.setQueryData<PublicDanmakuItem[]>(
        ["web", "danmakus", vars.episodeId, vars.bucket],
        (prev) => (prev ?? []).filter((item) => item.id !== vars.danmakuId),
      );
      queryClient.setQueryData<AnimeInteractionOverview>(
        ["web", "interaction", "overview", vars.animeId, vars.bucket],
        (prev) =>
          prev
            ? {
                ...prev,
                danmakuCount: Math.max(0, prev.danmakuCount - 1),
              }
            : prev,
      );
    },
  });

  return {
    onDanmakuSent,
    onDanmakuSessionMismatch,
    deleteDanmaku: (
      danmakuId: string,
      episodeId: string,
      targetAnimeId: string,
    ) =>
      deleteMutation.mutate({
        danmakuId,
        episodeId,
        animeId: targetAnimeId,
        bucket: accountId ?? "guest",
      }),
    deletingDanmakuId: deleteMutation.isPending
      ? (deleteMutation.variables?.danmakuId ?? null)
      : null,
  };
}
