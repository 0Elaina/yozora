import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminEpisodeVideoSummary,
  formatDateTime,
  formatDuration,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Clapperboard, RotateCcw, Trash2 } from "lucide-react";
import { Link } from "react-router";
import type { AdminTableFeatures } from "@/components/DataTable";
import { EpisodeTypeBadge } from "@/features/episodes/components/EpisodeBadges";
import { ActiveVideoBadge, VideoStatusBadge } from "./VideoStatusBadge";

export interface VideoColumnsCallbacks {
  isBusy: boolean;
  onManageEpisode: (item: AdminEpisodeVideoSummary) => void;
  onRetry: (item: AdminEpisodeVideoSummary) => void;
  onRequestDelete: (item: AdminEpisodeVideoSummary) => void;
}

export function createVideoColumns({
  isBusy,
  onManageEpisode,
  onRetry,
  onRequestDelete,
}: VideoColumnsCallbacks): ColumnDef<
  AdminTableFeatures,
  AdminEpisodeVideoSummary
>[] {
  return [
    {
      id: "episode",
      header: "番剧与分集",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="min-w-56 space-y-1">
            <Link
              to={`/animes/${item.animeId}/episodes`}
              className="block truncate text-sm font-medium text-foreground hover:text-primary hover:underline"
            >
              {item.animeTitle}
            </Link>
            <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
              <EpisodeTypeBadge type={item.episodeType} />
              <span className="font-mono">第 {item.episodeNumber} 集</span>
              {item.episodeTitle && (
                <span className="truncate">{item.episodeTitle}</span>
              )}
            </div>
          </div>
        );
      },
    },
    {
      accessorKey: "status",
      header: "转码状态",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-1.5">
              <VideoStatusBadge status={item.status} />
              {item.active && <ActiveVideoBadge />}
            </div>
            {item.status === "FAILED" && item.errorMessage && (
              <p
                className="max-w-64 truncate text-xs text-destructive"
                title={item.errorMessage}
              >
                {item.errorMessage}
              </p>
            )}
          </div>
        );
      },
    },
    {
      accessorKey: "durationSeconds",
      header: "时长 / 尝试",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="flex items-center gap-2 font-mono text-xs text-muted-foreground">
            <span>
              {item.durationSeconds !== null
                ? formatDuration(item.durationSeconds)
                : "-"}
            </span>
            <Badge variant="secondary" className="font-mono text-[11px]">
              #{item.attemptCount}
            </Badge>
          </div>
        );
      },
    },
    {
      accessorKey: "updatedAt",
      header: "更新时间",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="space-y-0.5 font-mono text-xs text-muted-foreground">
            <p>{formatDateTime(item.updatedAt)}</p>
            {item.finishedAt && (
              <p className="text-[11px] opacity-80">
                完成 {formatDateTime(item.finishedAt)}
              </p>
            )}
          </div>
        );
      },
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const item = row.original;
        const canDelete = !item.active && item.status !== "PROCESSING";

        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isBusy}
              onClick={() => onManageEpisode(item)}
            >
              <Clapperboard className="mr-1 size-3.5" />
              管理版本
            </Button>
            {item.status === "FAILED" && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                disabled={isBusy}
                onClick={() => onRetry(item)}
              >
                <RotateCcw className="mr-1 size-3.5" />
                重试
              </Button>
            )}
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={!canDelete || isBusy}
              title={
                canDelete
                  ? undefined
                  : item.active
                    ? "当前生效视频请先在版本抽屉解绑后再废弃"
                    : "转码中的视频不可直接废弃"
              }
              className="text-destructive hover:text-destructive"
              onClick={() => onRequestDelete(item)}
            >
              <Trash2 className="mr-1 size-3.5" />
              废弃
            </Button>
          </div>
        );
      },
    },
  ];
}
