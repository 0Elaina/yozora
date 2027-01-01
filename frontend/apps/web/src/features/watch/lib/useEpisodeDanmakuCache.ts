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

/** 播放页弹幕发送回写与删除本人弹幕的缓存同步 Hook */
export function useEpisodeDanmakuCache(
  animeId: string | undefined,
  accountId: string | null,
) {
  const queryClient = useQueryClient();

  const onDanmakuSent = useCallback(
    (targetEpisodeId: string, created: PublicDanmakuItem) => {
      const bucket = accountId ?? "guest";
      queryClient.setQueryData<PublicDanmakuItem[]>(
        ["web", "danmakus", targetEpisodeId, bucket],
        (prev) => insertDanmakuSorted(prev ?? [], created),
      );
      if (animeId) {
        queryClient.setQueryData<AnimeInteractionOverview>(
          ["web", "interaction", "overview", animeId, bucket],
          (prev) =>
            prev ? { ...prev, danmakuCount: prev.danmakuCount + 1 } : prev,
        );
      }
    },
    [accountId, animeId, queryClient],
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
