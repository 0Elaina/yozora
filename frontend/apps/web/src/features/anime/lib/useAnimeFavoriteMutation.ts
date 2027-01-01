import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useLocation, useNavigate } from "react-router";
import { toast } from "sonner";
import { useWebAuth, webFavoriteApi } from "@/lib/client";

/** 番剧详情页与播放页复用的收藏/取消收藏操作 Hook */
export function useAnimeFavoriteMutation(animeId: string | undefined) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const location = useLocation();
  const authStatus = useWebAuth((state) => state.status);

  const mutation = useMutation({
    mutationFn: async (nextFavorited: boolean) => {
      if (!animeId) return nextFavorited;
      if (nextFavorited) {
        await webFavoriteApi.addFavorite(animeId);
      } else {
        await webFavoriteApi.removeFavorite(animeId);
      }
      return nextFavorited;
    },
    async onSuccess(nextFavorited) {
      toast.success(nextFavorited ? "已加入收藏" : "已取消收藏");
      if (!animeId) return;
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: ["web", "interaction", "overview", animeId],
        }),
        queryClient.invalidateQueries({
          queryKey: ["web", "favorites"],
        }),
      ]);
    },
  });

  const toggleFavorite = (currentFavorited: boolean | null | undefined) => {
    if (authStatus === "hydrating") return;
    if (authStatus !== "authenticated") {
      const redirect = `${location.pathname}${location.search}`;
      navigate(`/login?redirect=${encodeURIComponent(redirect)}`);
      return;
    }
    if (!animeId || mutation.isPending) return;
    mutation.mutate(!currentFavorited);
  };

  return {
    toggleFavorite,
    isPending: mutation.isPending,
  };
}
