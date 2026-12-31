import {
  EPISODE_VIDEO_STATUS_LABELS,
  type EpisodeVideoStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { CheckCircle2, Loader2, XCircle } from "lucide-react";

/** 视频转码状态徽章 */
export function VideoStatusBadge({ status }: { status: EpisodeVideoStatus }) {
  if (status === "PROCESSING") {
    return (
      <Badge
        variant="outline"
        className="border-amber-500/35 bg-amber-500/10 text-amber-700 dark:text-amber-300"
      >
        <Loader2 className="mr-1 size-3 animate-spin" />
        {EPISODE_VIDEO_STATUS_LABELS[status]}
      </Badge>
    );
  }

  if (status === "READY") {
    return (
      <Badge
        variant="outline"
        className="border-emerald-500/35 bg-emerald-500/10 text-emerald-700 dark:text-emerald-300"
      >
        <CheckCircle2 className="mr-1 size-3" />
        {EPISODE_VIDEO_STATUS_LABELS[status]}
      </Badge>
    );
  }

  return (
    <Badge
      variant="outline"
      className="border-destructive/40 bg-destructive/10 text-destructive"
    >
      <XCircle className="mr-1 size-3" />
      {EPISODE_VIDEO_STATUS_LABELS[status]}
    </Badge>
  );
}

/** 当前生效播放源标识徽章 */
export function ActiveVideoBadge() {
  return (
    <Badge
      variant="outline"
      className="border-primary/40 bg-primary/10 font-medium text-primary"
    >
      当前生效
    </Badge>
  );
}
