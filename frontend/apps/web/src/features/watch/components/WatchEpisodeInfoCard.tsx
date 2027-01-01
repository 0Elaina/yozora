import {
  EPISODE_TYPE_LABELS,
  formatDate,
  formatDuration,
  type PublicEpisodeDetail,
  type PublicEpisodePlaySource,
} from "@yozora/shared";

export interface WatchEpisodeInfoCardProps {
  currentLabel: string;
  episode: PublicEpisodeDetail | undefined;
  playSource: PublicEpisodePlaySource | undefined;
}

/** 播放页播放器下方的精简分集标题与简介卡（去除冗余清晰度与重复计数） */
export function WatchEpisodeInfoCard({
  currentLabel,
  episode,
  playSource,
}: WatchEpisodeInfoCardProps) {
  const durationSeconds =
    playSource?.durationSeconds ?? episode?.durationSeconds;

  const metaLine = [
    episode ? EPISODE_TYPE_LABELS[episode.episodeType] : null,
    durationSeconds !== null && durationSeconds !== undefined
      ? formatDuration(durationSeconds)
      : null,
    episode?.airDate ? `首播 ${formatDate(episode.airDate)}` : null,
  ]
    .filter((item): item is string => Boolean(item))
    .join(" · ");

  return (
    <section className="yozora-liquid-glass rounded-3xl px-6 py-5">
      <div className="space-y-1.5">
        <h1 className="font-display text-lg font-semibold tracking-tight text-foreground sm:text-xl">
          {currentLabel}
          {episode?.title ? ` · ${episode.title}` : ""}
        </h1>
        {metaLine && (
          <p className="text-xs text-muted-foreground">{metaLine}</p>
        )}
      </div>

      {episode?.summary?.trim() && (
        <p className="mt-4 border-t border-border/50 pt-4 text-sm leading-relaxed text-foreground/80 whitespace-pre-line">
          {episode.summary.trim()}
        </p>
      )}
    </section>
  );
}
