import {
  ANIME_SEASON_LABELS,
  type AnimeCategoryRef,
  type AnimeSearchHighlight,
  type AnimeSeason,
  type BroadcastStatus,
} from "@yozora/shared";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { cn } from "@yozora/ui/lib/utils";
import { Tv } from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";
import { HighlightText } from "./HighlightText";
import { YOZORA_SPRING } from "./MotionPrimitives";

export interface AnimeCardData {
  id: string;
  title: string;
  originalTitle?: string | null;
  coverUrl: string | null;
  category?: AnimeCategoryRef | null;
  releaseYear?: number | null;
  releaseSeason?: AnimeSeason | null;
  totalEpisodes?: number | null;
  publishedEpisodeCount?: number | null;
  broadcastStatus?: BroadcastStatus | null;
  averageScore?: number | null;
  highlights?: AnimeSearchHighlight | null;
}

export interface AnimeCardProps {
  anime: AnimeCardData;
  rank?: number;
  className?: string;
}

/** 统一格式化番剧已上架正片数量与完结状态文案（不将计数误标为最新集号） */
export function formatEpisodeBadge(
  anime: Pick<
    AnimeCardData,
    "broadcastStatus" | "publishedEpisodeCount" | "totalEpisodes"
  >,
): string | null {
  if (anime.broadcastStatus === "UPCOMING") return "即将开播";
  const published = anime.publishedEpisodeCount ?? 0;
  if (anime.broadcastStatus === "FINISHED") {
    if (anime.totalEpisodes && anime.totalEpisodes > 0) {
      return `全 ${anime.totalEpisodes} 集`;
    }
    return published > 0 ? `已完结 · ${published} 集` : "已完结";
  }
  if (published > 0) {
    return `已更新 ${published} 集`;
  }
  return anime.broadcastStatus === "AIRING" ? "连载中" : null;
}

/** 用户端跨页通用番剧海报卡片（首页 / 目录 / 时间表 / 榜单统一复用） */
export function AnimeCard({ anime, rank, className }: AnimeCardProps) {
  const episodeLabel = formatEpisodeBadge(anime);
  const subMeta = [
    anime.releaseYear
      ? `${anime.releaseYear}${anime.releaseSeason ? ` ${ANIME_SEASON_LABELS[anime.releaseSeason]}` : ""}`
      : null,
    anime.category?.name ?? null,
  ]
    .filter(Boolean)
    .join(" · ");

  const extraHighlight =
    anime.highlights?.alias ||
    anime.highlights?.originalTitle ||
    anime.highlights?.studio ||
    null;

  return (
    <motion.div
      whileHover={{ y: -5 }}
      whileTap={{ scale: 0.98 }}
      transition={YOZORA_SPRING}
      className={className}
    >
      <Link
        to={`/animes/${anime.id}`}
        className="group block rounded-2xl focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden"
      >
        <div className="relative aspect-[3/4] overflow-hidden rounded-2xl border border-border/55 bg-muted/40 shadow-sm transition-all duration-300 ease-out group-hover:border-primary/45 group-hover:shadow-[0_20px_40px_-16px_var(--canvas-glow-primary)]">
          {anime.coverUrl ? (
            <img
              src={anime.coverUrl}
              alt={anime.title}
              loading="lazy"
              className="size-full object-cover transition-transform duration-500 ease-out group-hover:scale-[1.045]"
            />
          ) : (
            <div className="flex size-full items-center justify-center text-muted-foreground/50">
              <Tv className="size-9" />
            </div>
          )}

          {/* 柔和底部渐变暗角，确保浅色封面上的角标同样清晰可读 */}
          <div className="pointer-events-none absolute inset-x-0 bottom-0 h-24 bg-linear-to-t from-black/78 via-black/28 to-transparent" />

          {rank !== undefined && (
            <span
              className={cn(
                "absolute top-2.5 left-2.5 flex h-6 min-w-6 items-center justify-center rounded-lg px-1.5 font-mono text-xs font-semibold backdrop-blur-md",
                rank === 1
                  ? "bg-amber-400/90 text-slate-950"
                  : rank === 2
                    ? "bg-slate-200/90 text-slate-900"
                    : rank === 3
                      ? "bg-orange-400/90 text-slate-950"
                      : "bg-black/55 text-white/90",
              )}
            >
              {rank}
            </span>
          )}

          {anime.averageScore !== null && anime.averageScore !== undefined && (
            <span className="absolute top-2.5 right-2.5 rounded-lg bg-black/55 px-2 py-0.5 font-mono text-xs font-semibold text-amber-300 backdrop-blur-md">
              {anime.averageScore.toFixed(1)}
            </span>
          )}

          {episodeLabel && (
            <span className="absolute bottom-2.5 left-2.5 max-w-[calc(100%-1.25rem)] truncate rounded-md bg-black/52 px-2 py-0.5 text-xs font-medium text-white/95 backdrop-blur-sm">
              {episodeLabel}
            </span>
          )}
        </div>

        <div className="mt-2.5 space-y-1 px-0.5">
          <h3 className="line-clamp-2 text-[15px] font-medium leading-snug text-foreground transition-colors group-hover:text-primary">
            <HighlightText
              fragment={anime.highlights?.title}
              fallback={anime.title}
            />
          </h3>

          {extraHighlight ? (
            <p className="truncate text-[13px] text-muted-foreground">
              <HighlightText fragment={extraHighlight} fallback="" />
            </p>
          ) : subMeta ? (
            <p className="truncate text-[13px] text-muted-foreground">
              {subMeta}
            </p>
          ) : null}
        </div>
      </Link>
    </motion.div>
  );
}

/** 与 AnimeCard 等比例对齐的骨架占位卡 */
export function AnimeCardSkeleton() {
  return (
    <div className="space-y-2.5">
      <Skeleton className="aspect-[3/4] w-full rounded-2xl" />
      <div className="space-y-1.5 px-0.5">
        <Skeleton className="h-4 w-4/5" />
        <Skeleton className="h-3 w-1/2" />
      </div>
    </div>
  );
}
