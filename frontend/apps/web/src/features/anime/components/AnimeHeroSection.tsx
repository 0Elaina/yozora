import {
  ANIME_REGION_LABELS,
  ANIME_SEASON_LABELS,
  type AnimeInteractionOverview,
  BROADCAST_STATUS_LABELS,
  BROADCAST_WEEKDAY_LABELS,
  formatDate,
  formatDuration,
  type PublicAnimeDetail,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import {
  Bookmark,
  BookmarkCheck,
  ChevronDown,
  ChevronUp,
  MessageSquare,
  MessagesSquare,
  Play,
  Star,
  Tv,
} from "lucide-react";
import { useState } from "react";
import { Link } from "react-router";
import { formatEpisodeBadge } from "@/components/AnimeCard";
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

const SUMMARY_COLLAPSE_THRESHOLD = 180;

/** 番剧详情页沉浸式头图与互动概览区 */
export function AnimeHeroSection({
  anime,
  overview,
  primaryAction,
  isFavoritePending,
  isAuthHydrating,
  onToggleFavorite,
}: AnimeHeroSectionProps) {
  const [summaryExpanded, setSummaryExpanded] = useState(false);

  const episodeBadge = formatEpisodeBadge(anime);
  const favorited = overview?.favorited === true;
  const backdropUrl = anime.bannerUrl ?? anime.coverUrl;
  const useBlurredCover = !anime.bannerUrl && Boolean(anime.coverUrl);

  const metaItems = [
    anime.releaseYear
      ? `${anime.releaseYear} 年${anime.releaseSeason ? ` ${ANIME_SEASON_LABELS[anime.releaseSeason]}` : ""}`
      : null,
    anime.region ? ANIME_REGION_LABELS[anime.region] : null,
    anime.studio ? anime.studio : null,
    anime.broadcastStatus === "AIRING" && anime.broadcastWeekday
      ? `每${BROADCAST_WEEKDAY_LABELS[anime.broadcastWeekday]}更新`
      : null,
    anime.releaseDate ? `首播 ${formatDate(anime.releaseDate)}` : null,
  ].filter((item): item is string => Boolean(item));

  const trimmedSummary = anime.summary?.trim() ?? "";
  const canToggleSummary = trimmedSummary.length > SUMMARY_COLLAPSE_THRESHOLD;

  return (
    <section className="relative overflow-hidden rounded-3xl border border-border/60 bg-slate-950 text-white shadow-lg">
      {/* 氛围背景图层：优先使用横版头图，缺失时柔和虚化封面兜底 */}
      {backdropUrl && (
        <img
          src={backdropUrl}
          alt=""
          aria-hidden="true"
          className={cn(
            "pointer-events-none absolute inset-0 size-full object-cover object-center",
            useBlurredCover
              ? "scale-110 opacity-40 blur-2xl"
              : "opacity-45 object-[50%_25%]",
          )}
        />
      )}
      <div className="pointer-events-none absolute inset-0 bg-linear-to-r from-slate-950/95 via-slate-950/82 to-slate-950/65" />
      <div className="pointer-events-none absolute inset-0 bg-linear-to-t from-slate-950 via-transparent to-slate-950/35" />

      <div className="relative z-10 grid gap-6 p-6 sm:p-8 lg:grid-cols-[220px_minmax(0,1fr)] lg:gap-8">
        {/* 左侧 3:4 封面海报 */}
        <div className="mx-auto w-44 shrink-0 sm:w-52 lg:mx-0 lg:w-full">
          <div className="aspect-[3/4] overflow-hidden rounded-2xl border border-white/15 bg-white/5 shadow-2xl">
            {anime.coverUrl ? (
              <img
                src={anime.coverUrl}
                alt={anime.title}
                className="size-full object-cover"
              />
            ) : (
              <div className="flex size-full items-center justify-center text-white/40">
                <Tv className="size-10" />
              </div>
            )}
          </div>
        </div>

        {/* 右侧主体资料、互动指标与操作 */}
        <div className="flex min-w-0 flex-col justify-between gap-5">
          <div className="space-y-3.5">
            {/* 状态与分类角标 */}
            <div className="flex flex-wrap items-center gap-2">
              <Badge className="border-primary/40 bg-primary/25 text-primary-foreground hover:bg-primary/30">
                {BROADCAST_STATUS_LABELS[anime.broadcastStatus]}
              </Badge>
              <Link
                to={`/animes?categoryId=${encodeURIComponent(anime.category.id)}`}
                className="rounded-full border border-white/15 bg-white/10 px-2.5 py-0.5 text-xs font-medium text-white/90 transition-colors hover:bg-white/20"
              >
                {anime.category.name}
              </Link>
              {episodeBadge && (
                <span className="rounded-full border border-white/15 bg-black/30 px-2.5 py-0.5 text-xs text-white/80">
                  {episodeBadge}
                </span>
              )}
            </div>

            {/* 标题与原名/别名 */}
            <div className="space-y-1">
              <h1 className="text-2xl font-bold tracking-tight text-white sm:text-3xl">
                {anime.title}
              </h1>
              {anime.originalTitle && (
                <p className="text-sm text-white/70">{anime.originalTitle}</p>
              )}
              {anime.aliases.length > 0 && (
                <p className="line-clamp-1 text-xs text-white/55">
                  又名：{anime.aliases.slice(0, 4).join(" / ")}
                </p>
              )}
            </div>

            {/* 发行与制作元信息 */}
            {metaItems.length > 0 && (
              <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-white/75 sm:text-sm">
                {metaItems.map((item, idx) => (
                  <span key={item} className="inline-flex items-center gap-3">
                    {idx > 0 && <span className="text-white/30">·</span>}
                    <span>{item}</span>
                  </span>
                ))}
              </div>
            )}

            {/* 标签 */}
            {anime.tags.length > 0 && (
              <div className="flex flex-wrap gap-1.5">
                {anime.tags.map((tag) => (
                  <Link
                    key={tag.id}
                    to={`/animes?tagIds=${encodeURIComponent(tag.id)}`}
                    className="rounded-lg border border-white/12 bg-white/8 px-2.5 py-1 text-xs text-white/85 transition-colors hover:border-primary/50 hover:bg-primary/20 hover:text-white"
                  >
                    {tag.name}
                  </Link>
                ))}
              </div>
            )}

            {/* 简介 */}
            {trimmedSummary && (
              <div className="space-y-1.5">
                <p
                  className={cn(
                    "max-w-3xl text-sm leading-relaxed text-white/80 whitespace-pre-line",
                    !summaryExpanded && canToggleSummary && "line-clamp-3",
                  )}
                >
                  {trimmedSummary}
                </p>
                {canToggleSummary && (
                  <button
                    type="button"
                    onClick={() => setSummaryExpanded((prev) => !prev)}
                    className="inline-flex items-center gap-1 text-xs font-medium text-white/70 transition-colors hover:text-white"
                  >
                    {summaryExpanded ? (
                      <>
                        收起简介
                        <ChevronUp className="size-3.5" />
                      </>
                    ) : (
                      <>
                        展开简介
                        <ChevronDown className="size-3.5" />
                      </>
                    )}
                  </button>
                )}
              </div>
            )}
          </div>

          {/* 互动概览指标 + 主行动按钮 */}
          <div className="flex flex-col gap-4 border-t border-white/12 pt-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex flex-wrap items-center gap-x-6 gap-y-2.5">
              <div className="flex items-baseline gap-1.5">
                <Star className="size-4 self-center fill-amber-400 text-amber-400" />
                {overview &&
                overview.averageScore !== null &&
                overview.ratingCount > 0 ? (
                  <>
                    <span className="font-mono text-2xl font-bold text-amber-300">
                      {overview.averageScore.toFixed(1)}
                    </span>
                    <span className="text-xs text-white/60">
                      {overview.ratingCount} 人评分
                    </span>
                  </>
                ) : (
                  <span className="text-sm text-white/60">暂无评分</span>
                )}
              </div>

              <div className="flex items-center gap-4 text-xs text-white/75 sm:text-sm">
                <span className="inline-flex items-center gap-1.5">
                  <Bookmark className="size-3.5 text-white/60" />
                  <span className="font-mono font-medium text-white">
                    {overview?.favoriteCount ?? 0}
                  </span>
                  <span className="text-white/60">收藏</span>
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <MessageSquare className="size-3.5 text-white/60" />
                  <span className="font-mono font-medium text-white">
                    {overview?.danmakuCount ?? 0}
                  </span>
                  <span className="text-white/60">弹幕</span>
                </span>
                <span className="inline-flex items-center gap-1.5">
                  <MessagesSquare className="size-3.5 text-white/60" />
                  <span className="font-mono font-medium text-white">
                    {overview?.commentCount ?? 0}
                  </span>
                  <span className="text-white/60">评论</span>
                </span>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              {primaryAction ? (
                <Button asChild size="lg" className="rounded-full px-6">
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
              ) : (
                <Button size="lg" disabled className="rounded-full px-6">
                  <Play className="size-4" />
                  暂无可播分集
                </Button>
              )}

              <Button
                type="button"
                size="lg"
                variant={favorited ? "secondary" : "outline"}
                disabled={isFavoritePending || isAuthHydrating}
                onClick={onToggleFavorite}
                className={cn(
                  "rounded-full px-5",
                  !favorited &&
                    "border-white/25 bg-white/10 text-white hover:bg-white/20 hover:text-white",
                )}
              >
                {favorited ? (
                  <>
                    <BookmarkCheck className="size-4 text-primary" />
                    已收藏
                  </>
                ) : (
                  <>
                    <Bookmark className="size-4" />
                    收藏
                  </>
                )}
              </Button>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
