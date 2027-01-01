import {
  ANIME_SEASON_LABELS,
  type AnimeRankingItem,
  BROADCAST_STATUS_LABELS,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { cn } from "@yozora/ui/lib/utils";
import Autoplay from "embla-carousel-autoplay";
import useEmblaCarousel from "embla-carousel-react";
import { ArrowRight, ChevronLeft, ChevronRight, Tv } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "react-router";

export interface HeroCarouselProps {
  items: AnimeRankingItem[];
  isLoading: boolean;
}

/** 首页焦点轮播舞台（柔和封面氛围背光 + 完整竖版海报构图 + Embla 自动轮播） */
export function HeroCarousel({ items, isLoading }: HeroCarouselProps) {
  const autoplay = useRef(
    Autoplay({ delay: 6000, stopOnInteraction: false, stopOnMouseEnter: true }),
  );
  const [emblaRef, emblaApi] = useEmblaCarousel(
    { loop: items.length > 1 },
    items.length > 1 ? [autoplay.current] : [],
  );
  const [selectedIndex, setSelectedIndex] = useState(0);

  const onSelect = useCallback(() => {
    if (!emblaApi) return;
    setSelectedIndex(emblaApi.selectedScrollSnap());
  }, [emblaApi]);

  useEffect(() => {
    if (!emblaApi) return;
    onSelect();
    emblaApi.on("select", onSelect);
    emblaApi.on("reInit", onSelect);
    return () => {
      emblaApi.off("select", onSelect);
      emblaApi.off("reInit", onSelect);
    };
  }, [emblaApi, onSelect]);

  if (isLoading) {
    return (
      <Skeleton className="h-[380px] w-full rounded-[28px] sm:h-[420px]" />
    );
  }

  if (items.length === 0) {
    return null;
  }

  const activeItem = items[selectedIndex] ?? items[0];

  return (
    <section className="relative overflow-hidden rounded-[28px] border border-border/60 bg-card/55 shadow-[0_24px_60px_-28px_rgb(15_23_42/0.32)]">
      {/* 随当前番剧海报动态呼吸的环境光背板 */}
      <AnimatePresence mode="wait">
        {activeItem?.coverUrl && (
          <motion.img
            key={activeItem.id}
            src={activeItem.coverUrl}
            alt=""
            aria-hidden="true"
            initial={{ opacity: 0, scale: 1.18 }}
            animate={{ opacity: 0.34, scale: 1.24 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.65, ease: "easeOut" }}
            className="pointer-events-none absolute inset-0 size-full object-cover blur-3xl saturate-150 dark:opacity-38"
          />
        )}
      </AnimatePresence>

      {/* 双主题柔和可读性渐变遮罩 */}
      <div className="pointer-events-none absolute inset-0 bg-linear-to-r from-background/92 via-background/72 to-background/45 dark:from-background/92 dark:via-background/74 dark:to-background/52" />

      <div ref={emblaRef} className="relative overflow-hidden">
        <div className="flex">
          {items.map((item) => {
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
                className="min-w-0 shrink-0 grow-0 basis-full px-6 py-8 sm:px-10 sm:py-10 lg:px-14 lg:py-11"
              >
                <div className="grid items-center gap-8 md:grid-cols-12">
                  <div className="space-y-5 md:col-span-7 lg:col-span-8">
                    <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
                      <span className="yozora-liquid-glass inline-flex items-center rounded-full px-2.5 py-0.5 font-mono font-medium text-primary">
                        热度 #{item.rank}
                      </span>
                      <span>{metaParts.join(" · ")}</span>
                    </div>

                    <div className="space-y-2">
                      <h1 className="font-display line-clamp-2 text-2xl font-semibold tracking-tight text-foreground sm:text-4xl sm:leading-[1.15]">
                        {item.title}
                      </h1>
                      {item.originalTitle && (
                        <p className="line-clamp-1 text-sm text-muted-foreground">
                          {item.originalTitle}
                        </p>
                      )}
                    </div>

                    {item.tags.length > 0 && (
                      <div className="flex flex-wrap gap-1.5">
                        {item.tags.slice(0, 5).map((tag) => (
                          <Badge
                            key={tag.id}
                            variant="secondary"
                            className="rounded-full bg-background/60 px-2.5 py-0.5 text-xs font-normal backdrop-blur-sm"
                          >
                            {tag.name}
                          </Badge>
                        ))}
                      </div>
                    )}

                    <div className="flex flex-wrap items-center gap-5 pt-1 text-sm">
                      {item.averageScore !== null && (
                        <div className="flex items-baseline gap-1">
                          <span className="font-mono text-2xl font-semibold text-amber-500 dark:text-amber-300">
                            {item.averageScore.toFixed(1)}
                          </span>
                          <span className="text-xs text-muted-foreground">
                            分 ({item.ratingCount})
                          </span>
                        </div>
                      )}
                      <div className="text-xs text-muted-foreground">
                        收藏{" "}
                        <span className="font-mono font-medium text-foreground">
                          {item.favoriteCount.toLocaleString()}
                        </span>
                      </div>
                      <div className="text-xs text-muted-foreground">
                        弹幕{" "}
                        <span className="font-mono font-medium text-foreground">
                          {item.danmakuCount.toLocaleString()}
                        </span>
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center gap-3 pt-1">
                      <Button asChild size="lg" className="rounded-full px-6">
                        <Link to={`/animes/${item.id}`}>
                          查看详情
                          <ArrowRight className="ml-1.5 size-4" />
                        </Link>
                      </Button>
                    </div>
                  </div>

                  <div className="flex justify-center md:col-span-5 md:justify-end lg:col-span-4">
                    <Link
                      to={`/animes/${item.id}`}
                      className="group relative block w-44 sm:w-52 lg:w-56"
                    >
                      <div className="relative aspect-[3/4] overflow-hidden rounded-2xl border border-white/25 bg-muted/50 shadow-[0_24px_48px_-16px_rgb(0_0_0/0.55)] transition-transform duration-500 ease-out group-hover:-translate-y-1 group-hover:scale-[1.02]">
                        {item.coverUrl ? (
                          <img
                            src={item.coverUrl}
                            alt={item.title}
                            className="size-full object-cover"
                          />
                        ) : (
                          <div className="flex size-full items-center justify-center text-muted-foreground">
                            <Tv className="size-10" />
                          </div>
                        )}
                      </div>
                    </Link>
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      </div>

      {items.length > 1 && (
        <div className="relative flex items-center justify-between gap-4 border-t border-border/40 px-6 py-3.5 sm:px-10 lg:px-14">
          <div className="flex items-center gap-1.5">
            {items.map((item, idx) => {
              const active = idx === selectedIndex;
              return (
                <button
                  key={item.id}
                  type="button"
                  aria-label={`切换到 ${item.title}`}
                  onClick={() => emblaApi?.scrollTo(idx)}
                  className={cn(
                    "h-1.5 rounded-full transition-all duration-300",
                    active
                      ? "w-8 bg-linear-to-r from-primary to-starlight"
                      : "w-2 bg-foreground/20 hover:bg-foreground/40",
                  )}
                />
              );
            })}
          </div>

          <div className="flex items-center gap-1.5">
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="上一部"
              className="yozora-liquid-glass size-8 rounded-full"
              onClick={() => emblaApi?.scrollPrev()}
            >
              <ChevronLeft className="size-4" />
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="下一部"
              className="yozora-liquid-glass size-8 rounded-full"
              onClick={() => emblaApi?.scrollNext()}
            >
              <ChevronRight className="size-4" />
            </Button>
          </div>
        </div>
      )}
    </section>
  );
}
