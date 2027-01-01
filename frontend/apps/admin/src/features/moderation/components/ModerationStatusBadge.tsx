import {
  COMMENT_STATUS_LABELS,
  DANMAKU_STATUS_LABELS,
  type ModerableCommentStatus,
  type ModerableDanmakuStatus,
  type ModerableReviewStatus,
  REVIEW_STATUS_LABELS,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";

/** 统一社区治理状态徽章（正常 / 隐藏 / 屏蔽） */
export function ModerationStatusBadge({
  status,
  kind,
}: {
  status:
    | ModerableDanmakuStatus
    | ModerableReviewStatus
    | ModerableCommentStatus;
  kind: "danmaku" | "review" | "comment";
}) {
  const label =
    kind === "danmaku"
      ? DANMAKU_STATUS_LABELS[status as ModerableDanmakuStatus]
      : kind === "review"
        ? REVIEW_STATUS_LABELS[status as ModerableReviewStatus]
        : COMMENT_STATUS_LABELS[status as ModerableCommentStatus];

  if (status === "NORMAL") {
    return (
      <Badge
        variant="outline"
        className="border-emerald-500/35 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
      >
        {label}
      </Badge>
    );
  }

  if (status === "HIDDEN") {
    return (
      <Badge
        variant="outline"
        className="border-amber-500/40 bg-amber-500/12 text-amber-700 dark:text-amber-300"
      >
        {label}
      </Badge>
    );
  }

  return (
    <Badge
      variant="outline"
      className="border-destructive/40 bg-destructive/10 text-destructive"
    >
      {label}
    </Badge>
  );
}
