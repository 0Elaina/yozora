import {
  EPISODE_TYPE_LABELS,
  type EpisodeType,
  formatDuration,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { cn } from "@yozora/ui/lib/utils";
import { Loader2 } from "lucide-react";

const EPISODE_TYPE_STYLES: Record<EpisodeType, string> = {
  MAIN: "border-primary/25 bg-primary/10 text-primary",
  SP: "border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300",
  PV: "border-border bg-muted text-muted-foreground",
};

export function EpisodeTypeBadge({ type }: { type: EpisodeType }) {
  return (
    <Badge
      variant="outline"
      className={cn("font-medium", EPISODE_TYPE_STYLES[type])}
    >
      {EPISODE_TYPE_LABELS[type]}
    </Badge>
  );
}

export function EpisodeVideoStatusBadge({
  activeVideoId,
  durationSeconds,
  hasProcessingVideo,
}: {
  activeVideoId: string | null;
  durationSeconds: number | null;
  hasProcessingVideo: boolean;
}) {
  if (hasProcessingVideo) {
    return (
      <Badge
        variant="outline"
        className="border-amber-500/30 bg-amber-500/10 text-amber-700 dark:text-amber-300"
      >
        <Loader2 className="mr-1 size-3 animate-spin" />
        {activeVideoId ? "可播 · 转码中" : "转码中"}
      </Badge>
    );
  }

  if (activeVideoId) {
    return (
      <Badge
        variant="outline"
        className="border-emerald-500/30 bg-emerald-500/10 font-mono text-emerald-700 dark:text-emerald-300"
      >
        {durationSeconds !== null
          ? `可播 · ${formatDuration(durationSeconds)}`
          : "可播"}
      </Badge>
    );
  }

  return (
    <Badge variant="outline" className="border-border/70 text-muted-foreground">
      未上传
    </Badge>
  );
}
