import {
  BROADCAST_STATUS_LABELS,
  type BroadcastStatus,
  PUBLISH_STATUS_LABELS,
  type PublishStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";

export function PublishStatusBadge({ status }: { status: PublishStatus }) {
  if (status === "PUBLISHED") {
    return <Badge variant="default">{PUBLISH_STATUS_LABELS[status]}</Badge>;
  }
  if (status === "OFFLINE") {
    return <Badge variant="outline">{PUBLISH_STATUS_LABELS[status]}</Badge>;
  }
  return <Badge variant="secondary">{PUBLISH_STATUS_LABELS[status]}</Badge>;
}

export function BroadcastStatusBadge({ status }: { status: BroadcastStatus }) {
  if (status === "AIRING") {
    return (
      <Badge
        variant="outline"
        className="border-primary/40 bg-primary/10 text-primary"
      >
        {BROADCAST_STATUS_LABELS[status]}
      </Badge>
    );
  }
  if (status === "UPCOMING") {
    return <Badge variant="secondary">{BROADCAST_STATUS_LABELS[status]}</Badge>;
  }
  return (
    <Badge variant="outline" className="text-muted-foreground">
      {BROADCAST_STATUS_LABELS[status]}
    </Badge>
  );
}
