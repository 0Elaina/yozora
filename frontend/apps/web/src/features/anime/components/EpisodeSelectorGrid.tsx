import {
  type EpisodeType,
  type EpisodeWatchProgress,
  formatDuration,
  type PublicEpisodeItem,
} from "@yozora/shared";
import { StateView } from "@yozora/ui/components/state-view";
import { cn } from "@yozora/ui/lib/utils";
import { Check, Film } from "lucide-react";
import { motion } from "motion/react";
import { useMemo, useState } from "react";
import { Link } from "react-router";
import {
  TabPanelTransition,
  YOZORA_SPRING,
  YOZORA_TAB_SPRING,
} from "@/components/MotionPrimitives";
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

/** 番剧详情页清爽液态玻璃选集区（去冗余装饰，保留核心集号、标题与细进度条） */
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
    <section className="yozora-liquid-glass rounded-3xl p-5 sm:p-6">
      <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <h2 className="font-display text-lg font-semibold tracking-tight text-foreground">
            选集
          </h2>
          {groups.length > 1 && (
            <div className="inline-flex items-center gap-1 rounded-full bg-foreground/[0.05] p-1 dark:bg-white/[0.06]">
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
                        transition={YOZORA_TAB_SPRING}
                        className="absolute inset-0 rounded-full bg-primary"
                      />
                    )}
                    <span className="relative z-10">
                      {group.label} {group.items.length}
                    </span>
                  </button>
                );
              })}
            </div>
          )}
        </div>

        <span className="font-mono text-xs text-muted-foreground">
          可播 {playableCount} / {episodes.length}
        </span>
      </div>

      <TabPanelTransition transitionKey={activeGroup.type}>
        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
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
            const subline =
              episode.title?.trim() ||
              (episode.durationSeconds !== null
                ? formatDuration(episode.durationSeconds)
                : null);

            if (!episode.playable) {
              return (
                <div
                  key={episode.id}
                  aria-disabled="true"
                  className="flex flex-col justify-between rounded-2xl border border-border/40 bg-foreground/[0.02] px-3.5 py-3 opacity-50 dark:bg-white/[0.02]"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-sm font-medium text-muted-foreground">
                      {label}
                    </span>
                    <span className="shrink-0 text-[10px] text-muted-foreground">
                      待上线
                    </span>
                  </div>
                  {subline && (
                    <p className="mt-1 truncate text-xs text-muted-foreground/80">
                      {subline}
                    </p>
                  )}
                </div>
              );
            }

            return (
              <motion.div
                key={episode.id}
                whileHover={{ y: -2 }}
                whileTap={{ scale: 0.98 }}
                transition={YOZORA_SPRING}
              >
                <Link
                  to={`/animes/${animeId}/watch/${episode.id}`}
                  className={cn(
                    "group relative flex h-full flex-col justify-between overflow-hidden rounded-2xl border px-3.5 py-3 transition-colors focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-hidden",
                    isLastWatched
                      ? "border-primary/45 bg-primary/12"
                      : "border-border/55 bg-background/45 hover:border-primary/45 hover:bg-primary/[0.07] dark:bg-white/[0.04]",
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span
                      className={cn(
                        "truncate text-sm font-medium transition-colors group-hover:text-primary",
                        isLastWatched ? "text-primary" : "text-foreground",
                      )}
                    >
                      {label}
                    </span>

                    {progress?.completed ? (
                      <span
                        title="已看完"
                        className="inline-flex size-4 shrink-0 items-center justify-center rounded-full bg-emerald-500/18 text-emerald-600 dark:text-emerald-300"
                      >
                        <Check className="size-2.5 stroke-[2.75]" />
                      </span>
                    ) : isLastWatched ? (
                      <span
                        title="上次看到"
                        className="size-2 shrink-0 rounded-full bg-primary"
                      />
                    ) : null}
                  </div>

                  {subline && (
                    <p className="mt-1 truncate text-xs text-muted-foreground">
                      {subline}
                    </p>
                  )}

                  {progress && percent > 0 && (
                    <div className="absolute inset-x-0 bottom-0 h-0.5 bg-foreground/8">
                      <div
                        className={cn(
                          "h-full",
                          progress.completed ? "bg-emerald-500" : "bg-primary",
                        )}
                        style={{
                          width: `${progress.completed ? 100 : percent}%`,
                        }}
                      />
                    </div>
                  )}
                </Link>
              </motion.div>
            );
          })}
        </div>
      </TabPanelTransition>
    </section>
  );
}
