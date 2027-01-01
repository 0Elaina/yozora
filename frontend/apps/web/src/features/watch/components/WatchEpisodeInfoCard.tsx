import {
  EPISODE_TYPE_LABELS,
  formatDate,
  formatDuration,
  type PublicEpisodeDetail,
  type PublicEpisodePlaySource,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Clock } from "lucide-react";

export interface WatchEpisodeInfoCardProps {
  currentLabel: string;
  episode: PublicEpisodeDetail | undefined;
  playSource: PublicEpisodePlaySource | undefined;
  danmakuCount: number;
}

/** 播放页播放器下方的分集标题、清晰度档位与剧情简介卡 */
export function WatchEpisodeInfoCard({
  currentLabel,
  episode,
  playSource,
  danmakuCount,
}: WatchEpisodeInfoCardProps) {
  const durationSeconds =
    playSource?.durationSeconds ?? episode?.durationSeconds;

  return (
    <section className="yozora-surface rounded-3xl p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            {episode && (
              <Badge variant="secondary" className="text-xs">
                {EPISODE_TYPE_LABELS[episode.episodeType]}
              </Badge>
            )}
            <h1 className="text-lg font-semibold tracking-tight text-foreground sm:text-xl">
              {currentLabel}
              {episode?.title ? ` · ${episode.title}` : ""}
            </h1>
          </div>
          {episode?.originalTitle && (
            <p className="text-xs text-muted-foreground">
              {episode.originalTitle}
            </p>
          )}
        </div>

        {playSource && playSource.variants.length > 0 && (
          <div className="flex flex-wrap items-center gap-1.5">
            {playSource.variants.map((variant) => (
              <Badge
                key={variant.label}
                variant="outline"
                className="font-mono text-[11px]"
              >
                {variant.label}
              </Badge>
            ))}
          </div>
        )}
      </div>

      <div className="mt-3 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
        {durationSeconds !== null && durationSeconds !== undefined && (
          <span className="inline-flex items-center gap-1 font-mono">
            <Clock className="size-3.5" />
            {formatDuration(durationSeconds)}
          </span>
        )}
        {episode?.airDate && <span>首播 {formatDate(episode.airDate)}</span>}
        <span>弹幕 {danmakuCount} 条</span>
      </div>

      {episode?.summary?.trim() && (
        <p className="mt-4 border-t border-border/60 pt-4 text-sm leading-relaxed text-muted-foreground whitespace-pre-line">
          {episode.summary.trim()}
        </p>
      )}
    </section>
  );
}
