import { useQuery } from "@tanstack/react-query";
import { API_CODES, isApiError } from "@yozora/shared";
import type { AnimeCardData } from "@/components/AnimeCard";
import { PageReveal } from "@/components/MotionPrimitives";
import { webAnimeApi, webRankingApi, webSearchApi } from "@/lib/client";
import { AnimeShelfSection } from "./components/AnimeShelfSection";
import { HeroCarousel } from "./components/HeroCarousel";
import { TodayScheduleStrip } from "./components/TodayScheduleStrip";

/** 用户端首页：焦点轮播 + 每日放送 + 连载新番 / 高分口碑 / 最新上架 */
export function HomePage() {
  const hotQuery = useQuery({
    queryKey: ["web", "rankings", "home-hot"],
    queryFn: () => webRankingApi.getAnimeRanking({ type: "HOT", limit: 6 }),
    staleTime: 60_000,
  });

  const calendarQuery = useQuery({
    queryKey: ["web", "calendar"],
    queryFn: () => webAnimeApi.getCalendar(),
    staleTime: 60_000,
  });

  const airingQuery = useQuery({
    queryKey: ["web", "rankings", "home-airing"],
    queryFn: () => webRankingApi.getAnimeRanking({ type: "AIRING", limit: 12 }),
    staleTime: 60_000,
  });

  const scoreQuery = useQuery({
    queryKey: ["web", "rankings", "home-score"],
    queryFn: () => webRankingApi.getAnimeRanking({ type: "SCORE", limit: 12 }),
    staleTime: 60_000,
  });

  const newestQuery = useQuery({
    queryKey: ["web", "home", "newest"],
    queryFn: async (): Promise<AnimeCardData[]> => {
      try {
        const res = await webSearchApi.searchAnimes({
          sort: "NEWEST",
          page: 1,
          size: 12,
        });
        return res.items;
      } catch (error) {
        if (
          isApiError(error) &&
          error.code === API_CODES.SEARCH_ENGINE_UNAVAILABLE
        ) {
          const fallback = await webAnimeApi.pageAnimes({
            sort: "NEWEST",
            page: 1,
            size: 12,
          });
          return fallback.items;
        }
        throw error;
      }
    },
    staleTime: 60_000,
  });

  return (
    <PageReveal className="space-y-12">
      <HeroCarousel
        items={hotQuery.isError ? [] : (hotQuery.data?.items ?? [])}
        isLoading={hotQuery.isLoading}
      />

      <TodayScheduleStrip
        groups={calendarQuery.isError ? undefined : calendarQuery.data}
        isLoading={calendarQuery.isLoading}
        isError={calendarQuery.isError}
        onRetry={() => void calendarQuery.refetch()}
      />

      <AnimeShelfSection
        title="连载新番"
        moreHref="/rankings?type=AIRING"
        moreLabel="连载榜"
        items={airingQuery.isError ? [] : (airingQuery.data?.items ?? [])}
        isLoading={airingQuery.isLoading}
        isError={airingQuery.isError}
        onRetry={() => void airingQuery.refetch()}
      />

      <AnimeShelfSection
        title="高分口碑"
        moreHref="/rankings?type=SCORE"
        moreLabel="高分榜"
        items={scoreQuery.isError ? [] : (scoreQuery.data?.items ?? [])}
        isLoading={scoreQuery.isLoading}
        isError={scoreQuery.isError}
        onRetry={() => void scoreQuery.refetch()}
        showRank
      />

      <AnimeShelfSection
        title="最新上架"
        moreHref="/animes?sort=NEWEST"
        moreLabel="番剧目录"
        items={newestQuery.isError ? [] : (newestQuery.data ?? [])}
        isLoading={newestQuery.isLoading}
        isError={newestQuery.isError}
        onRetry={() => void newestQuery.refetch()}
      />
    </PageReveal>
  );
}
