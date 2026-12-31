import {
  EXTERNAL_SOURCE_LABELS,
  EXTERNAL_SYNC_STATUS_LABELS,
  type ExternalSource,
  type ExternalSyncStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";

export function ImportStatusBadge({ imported }: { imported: boolean }) {
  if (imported) {
    return (
      <Badge
        variant="outline"
        className="border-primary/40 bg-primary/10 text-primary"
      >
        已导入
      </Badge>
    );
  }
  return (
    <Badge variant="outline" className="text-muted-foreground">
      未导入
    </Badge>
  );
}

export function SyncStatusBadge({
  status,
}: {
  status: ExternalSyncStatus | null;
}) {
  if (status === "SUCCEEDED") {
    return (
      <Badge
        variant="outline"
        className="border-primary/40 bg-primary/10 text-primary"
      >
        {EXTERNAL_SYNC_STATUS_LABELS[status]}
      </Badge>
    );
  }
  if (status === "FAILED") {
    return (
      <Badge variant="destructive">{EXTERNAL_SYNC_STATUS_LABELS[status]}</Badge>
    );
  }
  return (
    <Badge variant="secondary" className="text-muted-foreground">
      未同步
    </Badge>
  );
}

export function ExternalSourceBadge({ source }: { source: ExternalSource }) {
  return (
    <Badge
      variant="outline"
      className="border-starlight/40 bg-starlight/10 text-starlight"
    >
      {EXTERNAL_SOURCE_LABELS[source]}
    </Badge>
  );
}
