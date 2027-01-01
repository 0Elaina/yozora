import {
  type EpisodeType,
  type EpisodeWatchProgress,
  formatDate,
  formatDuration,
  type PublicEpisodeItem,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import { CheckCircle2, Clock, Film, Play } from "lucide-react";
import { motion } from "motion/react";
import { useMemo, useState } from "react";
import { Link } from "react-router";
import {
  computeProgressPercent,
  formatEpisodeLabel,
  groupEpisodesByType,
} from "../lib/episode-helpers";

export interface EpisodeSelectorGridProps {
  animeId: string;
  episodes: readonly PublicEpisodeItem[];
  progressMap: ReadonlyMap<string, EpisodeWatchProgress>;
  lastWatchedEpisodeId?: string | null;
}

/** 番剧详情页按类型分组的分集选集区（含单集观看进度与已看完标记） */
export function EpisodeSelectorGrid({
  animeId,
  episodes,
  progressMap,
  lastWatchedEpisodeId,
}: EpisodeSelectorGridProps) {
  const groups = useMemo(() => groupEpisodesByType(episodes), [episodes]);
  const [selectedType, setSelectedType] = useState<EpisodeType | null>(null);

  const defaultType = useMemo<EpisodeType | null>(() => {
    if (lastWatchedEpisodeId) {
      const matched = episodes.find((item) => item.id === lastWatchedEpisodeId);
      if (matched) return matched.episodeType;
    }
    return groups[0]?.type ?? null;
  }, [episodes, groups, lastWatchedEpisodeId]);

  const activeType =
    selectedType && groups.some((group) => group.type === selectedType)
      ? selectedType
      : defaultType;

  const activeGroup =
    groups.find((group) => group.type === activeType) ?? groups[0] ?? null;

  const playableCount = useMemo(
    () => episodes.filter((item) => item.playable).length,
    [episodes],
  );

  if (episodes.length === 0 || !activeGroup) {
    return (
      <StateView
        icon={<Film className="size-5" />}
        title="暂无分集信息"
        description="该番剧尚未上架分集内容"
        className="rounded-3xl"
      />
    );
  }

  return (
    <section className="yozora-surface rounded-3xl p-5 sm:p-6">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <h2 className="text-lg font-semibold tracking-tight text-foreground">
            选集播放
          </h2>
          {groups.length > 1 && (
            <div className="flex items-center gap-1 rounded-full border border-border/60 bg-muted/40 p-1">
              {groups.map((group) => {
                const isActive = group.type === activeGroup.type;
                return (
                  <button
                    key={group.type}
                    type="button"
                    onClick={() => setSelectedType(group.type)}
                    className={cn(
                      "relative rounded-full px-3 py-1 text-xs font-medium transition-colors",
                      isActive
                        ? "text-primary-foreground"
                        : "text-muted-foreground hover:text-foreground",
                    )}
                  >
                    {isActive && (
                      <motion.span
                        layoutId="anime-detail-episode-tab"
                        transition={{
                          type: "spring",
                          stiffness: 460,
                          damping: 34,
                        }}
                        className="absolute inset-0 rounded-full bg-primary"
                      />
                    )}
                    <span className="relative z-10">
                      {group.label} ({group.items.length})
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        <p className="text-xs text-muted-foreground">
          共 {episodes.length} 集 · 可播 {playableCount} 集
        </p>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
        {activeGroup.items.map((episode) => {
          const progress = progressMap.get(episode.id);
          const percent = progress
            ? computeProgressPercent(
                progress.progressSeconds,
                progress.durationSeconds,
              )
            : 0;
          const isLastWatched = episode.id === lastWatchedEpisodeId;
          const label = formatEpisodeLabel(episode);

          const cardInner = (
            <>
              <div className="flex items-start justify-between gap-2">
                <div className="flex min-w-0 items-center gap-2">
                  <span
                    className={cn(
                      "inline-flex size-7 shrink-0 items-center justify-center rounded-lg",
                      episode.playable
                        ? "bg-primary/12 text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground"
                        : "bg-muted text-muted-foreground/60",
                    )}
                  >
                    <Play className="size-3.5 fill-current" />
                  </span>
                  <span className="truncate font-medium text-foreground">
                    {label}
                  </span>
                </div>

                {!episode.playable ? (
                  <Badge
                    variant="secondary"
                    className="shrink-0 text-[11px] text-muted-foreground"
                  >
                    暂不可播
                  </Badge>
                ) : progress?.completed ? (
                  <Badge
                    variant="outline"
                    className="shrink-0 gap-1 border-emerald-500/35 bg-emerald-500/10 text-[11px] text-emerald-500"
                  >
                    <CheckCircle2 className="size-3" />
                    已看完
                  </Badge>
                ) : isLastWatched ? (
                  <Badge
                    variant="outline"
                    className="shrink-0 border-primary/40 bg-primary/10 text-[11px] text-primary"
                  >
                    上次看到
                  </Badge>
                ) : null}
              </div>

              <p className="mt-2 line-clamp-1 text-xs text-muted-foreground">
                {episode.title?.trim() || "暂无分集标题"}
              </p>

              <div className="mt-3 flex items-center justify-between gap-2 text-[11px] text-muted-foreground/85">
                <span className="inline-flex items-center gap-1 font-mono">
                  <Clock className="size-3" />
                  {episode.durationSeconds !== null
                    ? formatDuration(episode.durationSeconds)
                    : episode.airDate
                      ? formatDate(episode.airDate)
                      : "-"}
                </span>

                {progress &&
                  !progress.completed &&
                  progress.progressSeconds > 0 && (
                    <span className="font-mono text-primary">
                      看到 {formatDuration(progress.progressSeconds)}
                    </span>
                  )}
              </div>

              {progress && percent > 0 && (
                <div className="mt-2.5 h-1 w-full overflow-hidden rounded-full bg-muted">
                  <div
                    className={cn(
                      "h-full rounded-full transition-all",
                      progress.completed ? "bg-emerald-500" : "bg-primary",
                    )}
                    style={{ width: `${progress.completed ? 100 : percent}%` }}
                  />
                </div>
              )}
            </>
          );

          if (!episode.playable) {
            return (
              <div
                key={episode.id}
                aria-disabled="true"
                className="flex flex-col justify-between rounded-2xl border border-border/50 bg-muted/25 p-3.5 opacity-65"
              >
                {cardInner}
              </div>
            );
          }

          return (
            <Link
              key={episode.id}
              to={`/animes/${animeId}/watch/${episode.id}`}
              className={cn(
                "group flex flex-col justify-between rounded-2xl border p-3.5 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/45 hover:bg-primary/[0.04] focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden",
                isLastWatched
                  ? "border-primary/45 bg-primary/[0.06]"
                  : "border-border/65 bg-background/55",
              )}
            >
              {cardInner}
            </Link>
          );
        })}
      </div>
    </section>
  );
}
