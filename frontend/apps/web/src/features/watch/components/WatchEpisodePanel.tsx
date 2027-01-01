import {
  type EpisodeType,
  type EpisodeWatchProgress,
  formatDuration,
  type PublicEpisodeItem,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Label } from "@yozora/ui/components/label";
import { Switch } from "@yozora/ui/components/switch";
import { cn } from "@yozora/ui/lib/utils";
import { CheckCircle2, Play } from "lucide-react";
import { useMemo, useState } from "react";
import { Link } from "react-router";
import { TabPanelTransition } from "@/components/MotionPrimitives";
import {
  formatEpisodeLabel,
  groupEpisodesByType,
} from "@/features/anime/lib/episode-helpers";

export interface WatchEpisodePanelProps {
  animeId: string;
  currentEpisodeId: string;
  episodes: readonly PublicEpisodeItem[];
  progressMap: ReadonlyMap<string, EpisodeWatchProgress>;
  autoNext: boolean;
  onAutoNextChange: (enabled: boolean) => void;
}

/** 播放页右侧选集切换与自动连播开关面板 */
export function WatchEpisodePanel({
  animeId,
  currentEpisodeId,
  episodes,
  progressMap,
  autoNext,
  onAutoNextChange,
}: WatchEpisodePanelProps) {
  const groups = useMemo(() => groupEpisodesByType(episodes), [episodes]);
  const [selectedType, setSelectedType] = useState<EpisodeType | null>(null);

  const currentEpisodeType = useMemo(
    () =>
      episodes.find((item) => item.id === currentEpisodeId)?.episodeType ??
      groups[0]?.type ??
      null,
    [currentEpisodeId, episodes, groups],
  );

  const activeType =
    selectedType && groups.some((group) => group.type === selectedType)
      ? selectedType
      : currentEpisodeType;

  const activeGroup =
    groups.find((group) => group.type === activeType) ?? groups[0] ?? null;

  return (
    <div className="flex flex-col gap-3">
      <div className="flex items-center justify-between gap-2 border-b border-border/60 pb-3">
        <span className="text-[13px] text-muted-foreground">
          共 {episodes.length} 集
        </span>
        <div className="flex items-center gap-2">
          <Label
            htmlFor="watch-auto-next"
            className="cursor-pointer text-[13px] font-normal text-muted-foreground"
          >
            自动连播
          </Label>
          <Switch
            id="watch-auto-next"
            checked={autoNext}
            onCheckedChange={onAutoNextChange}
          />
        </div>
      </div>

      {groups.length > 1 && activeGroup && (
        <div className="flex flex-wrap gap-1.5">
          {groups.map((group) => {
            const isActive = group.type === activeGroup.type;
            return (
              <button
                key={group.type}
                type="button"
                onClick={() => setSelectedType(group.type)}
                className={cn(
                  "rounded-full px-3 py-1 text-[13px] font-medium transition-colors",
                  isActive
                    ? "bg-primary text-primary-foreground"
                    : "bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground",
                )}
              >
                {group.label} ({group.items.length})
              </button>
            );
          })}
        </div>
      )}

      {!activeGroup || activeGroup.items.length === 0 ? (
        <p className="py-10 text-center text-xs text-muted-foreground">
          暂无可选分集
        </p>
      ) : (
        <TabPanelTransition transitionKey={activeGroup.type}>
          <div className="max-h-[440px] space-y-1.5 overflow-y-auto pr-1 xl:max-h-[520px]">
            {activeGroup.items.map((episode) => {
              const isCurrent = episode.id === currentEpisodeId;
              const progress = progressMap.get(episode.id);
              const label = formatEpisodeLabel(episode);

              const content = (
                <>
                  <div className="flex min-w-0 flex-1 items-center gap-2.5">
                    <span
                      className={cn(
                        "inline-flex size-6 shrink-0 items-center justify-center rounded-md",
                        isCurrent
                          ? "bg-primary text-primary-foreground"
                          : episode.playable
                            ? "bg-muted text-muted-foreground group-hover:bg-primary/15 group-hover:text-primary"
                            : "bg-muted/60 text-muted-foreground/50",
                      )}
                    >
                      <Play className="size-3 fill-current" />
                    </span>
                    <div className="min-w-0 flex-1">
                      <div className="flex items-center gap-1.5">
                        <span
                          className={cn(
                            "truncate text-sm font-medium",
                            isCurrent ? "text-primary" : "text-foreground",
                          )}
                        >
                          {label}
                        </span>
                        {progress?.completed && (
                          <CheckCircle2 className="size-3.5 shrink-0 text-emerald-500" />
                        )}
                      </div>
                      {episode.title && (
                        <p className="mt-0.5 truncate text-[13px] text-muted-foreground">
                          {episode.title}
                        </p>
                      )}
                    </div>
                  </div>

                  <div className="flex shrink-0 flex-col items-end gap-0.5 text-[13px]">
                    {!episode.playable ? (
                      <Badge
                        variant="secondary"
                        className="h-5 px-1.5 text-xs text-muted-foreground"
                      >
                        暂不可播
                      </Badge>
                    ) : isCurrent ? (
                      <span className="font-medium text-primary">播放中</span>
                    ) : progress &&
                      !progress.completed &&
                      progress.progressSeconds > 0 ? (
                      <span className="font-mono text-primary/90">
                        {formatDuration(progress.progressSeconds)}
                      </span>
                    ) : episode.durationSeconds !== null ? (
                      <span className="font-mono text-muted-foreground">
                        {formatDuration(episode.durationSeconds)}
                      </span>
                    ) : null}
                  </div>
                </>
              );

              if (!episode.playable) {
                return (
                  <div
                    key={episode.id}
                    aria-disabled="true"
                    className="flex items-center justify-between gap-2 rounded-xl border border-transparent bg-muted/25 px-3 py-2.5 opacity-60"
                  >
                    {content}
                  </div>
                );
              }

              return (
                <Link
                  key={episode.id}
                  to={`/animes/${animeId}/watch/${episode.id}`}
                  aria-current={isCurrent ? "page" : undefined}
                  className={cn(
                    "group flex items-center justify-between gap-2 rounded-xl border px-3 py-2.5 transition-colors",
                    isCurrent
                      ? "border-primary/45 bg-primary/10"
                      : "border-transparent bg-background/45 hover:border-border/70 hover:bg-muted/50",
                  )}
                >
                  {content}
                </Link>
              );
            })}
          </div>
        </TabPanelTransition>
      )}
    </div>
  );
}
