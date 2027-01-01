import { useQueries } from "@tanstack/react-query";
import {
  ANIME_SEASON_LABELS,
  type AnimeRankingItem,
  BROADCAST_STATUS_LABELS,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { cn } from "@yozora/ui/lib/utils";
import Autoplay from "embla-carousel-autoplay";
import useEmblaCarousel from "embla-carousel-react";
import { ArrowRight, ChevronLeft, ChevronRight } from "lucide-react";
import { useRef } from "react";
import { Link } from "react-router";
import { webAnimeApi } from "@/lib/client";

export interface HeroCarouselProps {
  items: AnimeRankingItem[];
  isLoading: boolean;
}

/** 首页全幅番剧大图轮播（优先展示横幅头图 bannerUrl，仅悬停时在左右两侧浮现切换箭头） */
export function HeroCarousel({ items, isLoading }: HeroCarouselProps) {
  const autoplay = useRef(
    Autoplay({ delay: 6000, stopOnInteraction: false, stopOnMouseEnter: true }),
  );
  const [emblaRef, emblaApi] = useEmblaCarousel(
    { loop: items.length > 1 },
    items.length > 1 ? [autoplay.current] : [],
  );

  // 并发静默读取轮播番剧的缓存详情以优先呈现宽幅头图 bannerUrl 与简介
  const detailQueries = useQueries({
    queries: items.map((item) => ({
      queryKey: ["web", "animes", "detail", item.id],
      queryFn: () => webAnimeApi.getAnimeDetail(item.id),
      staleTime: 5 * 60_000,
      retry: false,
    })),
  });

  if (isLoading) {
    return (
      <Skeleton className="h-[340px] w-full rounded-[28px] sm:h-[420px] lg:h-[480px]" />
    );
  }

  if (items.length === 0) {
    return null;
  }

  return (
    <section
      aria-label="精选番剧轮播"
      className="group relative overflow-hidden rounded-[28px] border border-border/50 bg-slate-950 shadow-[0_28px_64px_-28px_rgb(15_23_42/0.5)]"
    >
      <div ref={emblaRef} className="overflow-hidden">
        <div className="flex">
          {items.map((item, idx) => {
            const detail = detailQueries[idx]?.data;
            const hasBanner = Boolean(detail?.bannerUrl);
            const imageUrl = detail?.bannerUrl || item.coverUrl;
            const summary = detail?.summary?.trim() || item.originalTitle;

            const metaParts = [
              item.releaseYear
                ? `${item.releaseYear}${item.releaseSeason ? ` ${ANIME_SEASON_LABELS[item.releaseSeason]}` : ""}`
                : null,
              item.category?.name ?? null,
              item.broadcastStatus
                ? BROADCAST_STATUS_LABELS[item.broadcastStatus]
                : null,
              item.publishedEpisodeCount > 0
                ? `${item.publishedEpisodeCount}${item.totalEpisodes ? ` / ${item.totalEpisodes}` : ""} 集`
                : null,
            ].filter(Boolean);

            return (
              <div
                key={item.id}
                className="relative h-[340px] min-w-0 shrink-0 grow-0 basis-full sm:h-[420px] lg:h-[480px]"
              >
                {imageUrl ? (
                  <img
                    src={imageUrl}
                    alt={item.title}
                    className={cn(
                      "size-full object-cover transition-transform duration-700 ease-out group-hover:scale-[1.02]",
                      hasBanner ? "object-center" : "object-[50%_22%]",
                    )}
                  />
                ) : (
                  <div className="size-full bg-linear-to-br from-slate-900 via-indigo-950/90 to-slate-950" />
                )}

                {/* 电影感底部与左下渐变暗角：保住右侧作画通透，同时确保前景文字在明暗图片上皆清晰 */}
                <div className="pointer-events-none absolute inset-0 bg-linear-to-t from-black/88 via-black/30 to-black/10" />
                <div className="pointer-events-none absolute inset-0 bg-linear-to-r from-black/70 via-black/22 to-transparent" />

                <Link
                  to={`/animes/${item.id}`}
                  aria-label={`查看 ${item.title}`}
                  className="absolute inset-0 z-10 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden"
                />

                <div className="pointer-events-none absolute inset-x-0 bottom-0 z-20 p-6 sm:p-10 lg:p-12">
                  <div className="max-w-2xl space-y-3.5">
                    <div className="flex flex-wrap items-center gap-2.5 text-xs text-white/80">
                      {item.averageScore !== null && (
                        <span className="rounded-md bg-amber-400/20 px-2 py-0.5 font-mono font-semibold text-amber-300 backdrop-blur-md">
                          {item.averageScore.toFixed(1)}
                        </span>
                      )}
                      <span>{metaParts.join(" · ")}</span>
                    </div>

                    <h1 className="font-display line-clamp-2 text-2xl font-semibold tracking-tight text-white sm:text-4xl sm:leading-[1.15]">
                      {item.title}
                    </h1>

                    {summary && (
                      <p className="line-clamp-2 max-w-xl text-sm leading-relaxed text-white/75">
                        {summary}
                      </p>
                    )}

                    <div className="flex flex-wrap items-center gap-2.5 pt-1">
                      <Button
                        asChild
                        size="default"
                        className="pointer-events-auto rounded-full px-5 shadow-lg"
                      >
                        <Link to={`/animes/${item.id}`}>
                          查看详情
                          <ArrowRight className="ml-1.5 size-4" />
                        </Link>
                      </Button>

                      {item.tags.slice(0, 3).map((tag) => (
                        <span
                          key={tag.id}
                          className="rounded-full border border-white/15 bg-white/10 px-2.5 py-1 text-xs text-white/85 backdrop-blur-md"
                        >
                          {tag.name}
                        </span>
                      ))}
                    </div>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {items.length > 1 && (
        <>
          <button
            type="button"
            aria-label="上一部"
            onClick={() => emblaApi?.scrollPrev()}
            className="pointer-events-none absolute top-1/2 left-4 z-30 flex size-11 -translate-y-1/2 scale-95 items-center justify-center rounded-full border border-white/20 bg-black/35 text-white opacity-0 shadow-lg backdrop-blur-xl transition-all duration-250 ease-out group-hover:pointer-events-auto group-hover:scale-100 group-hover:opacity-100 group-focus-within:pointer-events-auto group-focus-within:scale-100 group-focus-within:opacity-100 hover:bg-black/55 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden"
          >
            <ChevronLeft className="size-5" />
          </button>

          <button
            type="button"
            aria-label="下一部"
            onClick={() => emblaApi?.scrollNext()}
            className="pointer-events-none absolute top-1/2 right-4 z-30 flex size-11 -translate-y-1/2 scale-95 items-center justify-center rounded-full border border-white/20 bg-black/35 text-white opacity-0 shadow-lg backdrop-blur-xl transition-all duration-250 ease-out group-hover:pointer-events-auto group-hover:scale-100 group-hover:opacity-100 group-focus-within:pointer-events-auto group-focus-within:scale-100 group-focus-within:opacity-100 hover:bg-black/55 focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden"
          >
            <ChevronRight className="size-5" />
          </button>
        </>
      )}
    </section>
  );
}
