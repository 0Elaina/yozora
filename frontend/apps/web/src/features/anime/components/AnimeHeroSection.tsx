import {
  ANIME_REGION_LABELS,
  ANIME_SEASON_LABELS,
  type AnimeInteractionOverview,
  BROADCAST_STATUS_LABELS,
  BROADCAST_WEEKDAY_LABELS,
  type BroadcastStatus,
  formatDate,
  formatDuration,
  type PublicAnimeDetail,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import {
  Bookmark,
  BookmarkCheck,
  ChevronDown,
  ChevronUp,
  Info,
  Play,
  Star,
  Tv,
} from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { Link } from "react-router";
import { formatEpisodeBadge } from "@/components/AnimeCard";
import { YOZORA_EASE, YOZORA_SPRING } from "@/components/MotionPrimitives";
import {
  formatEpisodeLabel,
  type PrimaryPlayAction,
} from "../lib/episode-helpers";

export interface AnimeHeroSectionProps {
  anime: PublicAnimeDetail;
  overview: AnimeInteractionOverview | undefined;
  primaryAction: PrimaryPlayAction | null;
  isFavoritePending: boolean;
  isAuthHydrating: boolean;
  onToggleFavorite: () => void;
}

const SUMMARY_COLLAPSE_THRESHOLD = 140;

const STATUS_BADGE_STYLES: Record<BroadcastStatus, string> = {
  AIRING:
    "border-sky-500/35 bg-sky-500/15 text-sky-700 dark:border-sky-400/35 dark:bg-sky-400/15 dark:text-sky-300",
  FINISHED:
    "border-emerald-500/35 bg-emerald-500/15 text-emerald-700 dark:border-emerald-400/35 dark:bg-emerald-400/15 dark:text-emerald-300",
  UPCOMING:
    "border-violet-500/35 bg-violet-500/15 text-violet-700 dark:border-violet-400/35 dark:bg-violet-400/15 dark:text-violet-300",
};

const STATUS_DOT_STYLES: Record<BroadcastStatus, string> = {
  AIRING: "bg-sky-500 dark:bg-sky-300",
  FINISHED: "bg-emerald-500 dark:bg-emerald-300",
  UPCOMING: "bg-violet-500 dark:bg-violet-300",
};

/** 番剧详情页二次元液态玻璃头图区（精简主次、自适应深浅主题高对比度） */
export function AnimeHeroSection({
  anime,
  overview,
  primaryAction,
  isFavoritePending,
  isAuthHydrating,
  onToggleFavorite,
}: AnimeHeroSectionProps) {
  const [summaryExpanded, setSummaryExpanded] = useState(false);
  const [detailsOpen, setDetailsOpen] = useState(false);

  const episodeBadge = formatEpisodeBadge(anime);
  const favorited = overview?.favorited === true;
  const backdropUrl = anime.bannerUrl ?? anime.coverUrl;
  const useBlurredCover = !anime.bannerUrl && Boolean(anime.coverUrl);

  const quickMeta = [
    anime.releaseYear
      ? `${anime.releaseYear}${anime.releaseSeason ? ` ${ANIME_SEASON_LABELS[anime.releaseSeason]}` : ""}`
      : null,
    anime.category.name,
    episodeBadge,
  ]
    .filter((item): item is string => Boolean(item))
    .join(" · ");

  const extraFacts = [
    anime.studio ? { label: "制作", value: anime.studio } : null,
    anime.region
      ? { label: "地区", value: ANIME_REGION_LABELS[anime.region] }
      : null,
    anime.releaseDate
      ? { label: "首播", value: formatDate(anime.releaseDate) }
      : null,
    anime.broadcastStatus === "AIRING" && anime.broadcastWeekday
      ? {
          label: "更新",
          value: `每${BROADCAST_WEEKDAY_LABELS[anime.broadcastWeekday]}`,
        }
      : null,
    anime.aliases.length > 0
      ? { label: "又名", value: anime.aliases.slice(0, 4).join(" / ") }
      : null,
  ].filter((item): item is { label: string; value: string } => Boolean(item));

  const trimmedSummary = anime.summary?.trim() ?? "";
  const canToggleSummary = trimmedSummary.length > SUMMARY_COLLAPSE_THRESHOLD;
  const visibleTags = anime.tags.slice(0, 5);

  return (
    <section className="yozora-liquid-glass relative overflow-hidden rounded-3xl">
      {/* 柔和氛围头图底纹，自适应亮暗主题，不压暗前景层次 */}
      {backdropUrl && (
        <img
          src={backdropUrl}
          alt=""
          aria-hidden="true"
          className={cn(
            "pointer-events-none absolute inset-0 size-full object-cover",
            useBlurredCover
              ? "scale-115 opacity-18 blur-3xl dark:opacity-26"
              : "object-[50%_22%] opacity-18 blur-[2px] dark:opacity-28",
          )}
        />
      )}
      <div className="pointer-events-none absolute inset-0 bg-linear-to-r from-card/90 via-card/72 to-card/48 dark:from-background/88 dark:via-background/72 dark:to-background/45" />
      <div className="pointer-events-none absolute inset-0 bg-linear-to-t from-card/85 via-transparent to-transparent dark:from-background/85" />

      <div className="relative z-10 grid gap-7 p-6 sm:p-8 lg:grid-cols-[216px_minmax(0,1fr)] lg:gap-10">
        {/* 左侧 3:4 海报 */}
        <motion.div
          whileHover={{ y: -3, scale: 1.015 }}
          transition={YOZORA_SPRING}
          className="mx-auto w-44 shrink-0 sm:w-52 lg:mx-0 lg:w-full"
        >
          <div className="aspect-[3/4] overflow-hidden rounded-2xl border border-border/60 bg-muted/40 shadow-[0_20px_44px_-18px_rgb(15_23_42/0.45)]">
            {anime.coverUrl ? (
              <img
                src={anime.coverUrl}
                alt={anime.title}
                className="size-full object-cover"
              />
            ) : (
              <div className="flex size-full items-center justify-center text-muted-foreground/45">
                <Tv className="size-10" />
              </div>
            )}
          </div>
        </motion.div>

        {/* 右侧极简分层主信息 */}
        <div className="flex min-w-0 flex-col justify-between gap-6">
          <div className="space-y-4">
            {/* 第 1 层：高对比状态徽章 + 精简定位文本 */}
            <div className="flex flex-wrap items-center gap-3">
              <span
                className={cn(
                  "inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-[13px] font-medium",
                  STATUS_BADGE_STYLES[anime.broadcastStatus],
                )}
              >
                <span
                  className={cn(
                    "size-1.5 rounded-full",
                    STATUS_DOT_STYLES[anime.broadcastStatus],
                  )}
                />
                {BROADCAST_STATUS_LABELS[anime.broadcastStatus]}
              </span>
              {quickMeta && (
                <span className="text-xs text-muted-foreground sm:text-sm">
                  {quickMeta}
                </span>
              )}
            </div>

            {/* 第 2 层：主标题 + 轻原名 */}
            <div className="space-y-1">
              <h1 className="font-display text-2xl font-bold text-foreground sm:text-3xl lg:text-[34px] lg:leading-tight">
                {anime.title}
              </h1>
              {anime.originalTitle && (
                <p className="text-sm text-muted-foreground">
                  {anime.originalTitle}
                </p>
              )}
            </div>

            {/* 第 3 层：克制简介 + 精简标签流 */}
            {trimmedSummary && (
              <div className="space-y-1.5">
                <p
                  className={cn(
                    "max-w-2xl text-[15px] leading-relaxed text-foreground/85 whitespace-pre-line",
                    !summaryExpanded && canToggleSummary && "line-clamp-3",
                  )}
                >
                  {trimmedSummary}
                </p>
                {canToggleSummary && (
                  <button
                    type="button"
                    onClick={() => setSummaryExpanded((prev) => !prev)}
                    className="inline-flex items-center gap-1 text-[13px] font-medium text-muted-foreground transition-colors hover:text-primary"
                  >
                    {summaryExpanded ? "收起简介" : "展开简介"}
                    {summaryExpanded ? (
                      <ChevronUp className="size-3.5" />
                    ) : (
                      <ChevronDown className="size-3.5" />
                    )}
                  </button>
                )}
              </div>
            )}

            <div className="flex flex-wrap items-center gap-2">
              {visibleTags.map((tag) => (
                <Link
                  key={tag.id}
                  to={`/animes?tagIds=${encodeURIComponent(tag.id)}`}
                  className="rounded-full bg-foreground/[0.06] px-3.5 py-1 text-[13px] text-foreground/85 transition-colors hover:bg-primary/15 hover:text-primary dark:bg-white/[0.08]"
                >
                  {tag.name}
                </Link>
              ))}
              {extraFacts.length > 0 && (
                <button
                  type="button"
                  onClick={() => setDetailsOpen((prev) => !prev)}
                  className="inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[13px] text-muted-foreground transition-colors hover:bg-foreground/[0.06] hover:text-foreground"
                >
                  <Info className="size-3.5" />
                  {detailsOpen ? "收起资料" : "作品资料"}
                </button>
              )}
            </div>

            <AnimatePresence initial={false}>
              {detailsOpen && extraFacts.length > 0 && (
                <motion.dl
                  initial={{ opacity: 0, height: 0 }}
                  animate={{ opacity: 1, height: "auto" }}
                  exit={{ opacity: 0, height: 0 }}
                  transition={{ duration: 0.24, ease: YOZORA_EASE }}
                  className="overflow-hidden"
                >
                  <div className="grid gap-x-6 gap-y-2.5 rounded-2xl border border-border/55 bg-background/45 px-4 py-3.5 text-[13px] sm:grid-cols-2 lg:grid-cols-3">
                    {extraFacts.map((fact) => (
                      <div key={fact.label} className="flex gap-2">
                        <dt className="shrink-0 text-muted-foreground">
                          {fact.label}
                        </dt>
                        <dd className="min-w-0 truncate text-foreground/90">
                          {fact.value}
                        </dd>
                      </div>
                    ))}
                  </div>
                </motion.dl>
              )}
            </AnimatePresence>
          </div>

          {/* 第 4 层：核心评分 + 主行动按钮 */}
          <div className="flex flex-wrap items-center justify-between gap-4 border-t border-border/50 pt-5">
            <div className="flex flex-wrap items-baseline gap-x-5 gap-y-1">
              <div className="flex items-center gap-1.5">
                <Star className="size-4.5 fill-amber-400 text-amber-400" />
                {overview &&
                overview.averageScore !== null &&
                overview.ratingCount > 0 ? (
                  <>
                    <span className="font-mono text-2xl font-bold tracking-tight text-foreground">
                      {overview.averageScore.toFixed(1)}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {overview.ratingCount} 人评分
                    </span>
                  </>
                ) : (
                  <span className="text-sm text-muted-foreground">
                    暂无评分
                  </span>
                )}
              </div>

              <span className="text-xs text-muted-foreground">
                {overview?.favoriteCount ?? 0} 收藏 ·{" "}
                {overview?.danmakuCount ?? 0} 弹幕 ·{" "}
                {overview?.commentCount ?? 0} 评论
              </span>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              {primaryAction ? (
                <motion.div
                  whileHover={{ scale: 1.02 }}
                  whileTap={{ scale: 0.97 }}
                  transition={YOZORA_SPRING}
                >
                  <Button
                    asChild
                    size="lg"
                    className="rounded-full px-6 shadow-[0_10px_28px_-10px_var(--canvas-glow-primary)]"
                  >
                    <Link
                      to={`/animes/${anime.id}/watch/${primaryAction.episode.id}`}
                    >
                      <Play className="size-4 fill-current" />
                      {primaryAction.mode === "resume" ? (
                        <span>
                          继续观看 · {formatEpisodeLabel(primaryAction.episode)}
                          {primaryAction.progress &&
                          !primaryAction.progress.completed &&
                          primaryAction.progress.progressSeconds > 0
                            ? ` (${formatDuration(primaryAction.progress.progressSeconds)})`
                            : ""}
                        </span>
                      ) : (
                        <span>
                          立即播放 · {formatEpisodeLabel(primaryAction.episode)}
                        </span>
                      )}
                    </Link>
                  </Button>
                </motion.div>
              ) : (
                <Button size="lg" disabled className="rounded-full px-6">
                  <Play className="size-4" />
                  暂无可播分集
                </Button>
              )}

              <motion.div
                whileHover={{ scale: 1.02 }}
                whileTap={{ scale: 0.95 }}
                transition={YOZORA_SPRING}
              >
                <Button
                  type="button"
                  size="lg"
                  variant={favorited ? "secondary" : "outline"}
                  disabled={isFavoritePending || isAuthHydrating}
                  onClick={onToggleFavorite}
                  className={cn(
                    "rounded-full px-5",
                    favorited
                      ? "border border-primary/35 bg-primary/14 text-primary hover:bg-primary/20"
                      : "yozora-liquid-glass yozora-liquid-glass-interactive border-border/70 text-foreground hover:bg-transparent",
                  )}
                >
                  {favorited ? (
                    <>
                      <BookmarkCheck className="size-4" />
                      已收藏
                    </>
                  ) : (
                    <>
                      <Bookmark className="size-4" />
                      收藏
                    </>
                  )}
                </Button>
              </motion.div>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
