import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminEpisodeVideoSummary,
  formatDateTime,
  formatDuration,
} from "@yozora/shared";
import { RotateCcw, Trash2 } from "lucide-react";
import { Link } from "react-router";
import type { AdminTableFeatures } from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";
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
              className="block truncate text-sm font-medium text-foreground transition-colors hover:text-primary"
            >
              {item.animeTitle}
            </Link>
            <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
              <EpisodeTypeBadge type={item.episodeType} />
              <span className="whitespace-nowrap font-mono">
                第 {item.episodeNumber} 集
              </span>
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
            <div className="flex items-center gap-1.5 whitespace-nowrap">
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
          <span className="whitespace-nowrap font-mono text-[13px] text-muted-foreground">
            {item.durationSeconds !== null
              ? formatDuration(item.durationSeconds)
              : "-"}{" "}
            · #{item.attemptCount}
          </span>
        );
      },
    },
    {
      accessorKey: "updatedAt",
      header: "更新时间",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-[13px] text-muted-foreground">
          {formatDateTime(row.original.updatedAt)}
        </span>
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const item = row.original;
        const canDelete = !item.active && item.status !== "PROCESSING";

        return (
          <RowActionsMenu
            primary={{
              label: "版本",
              disabled: isBusy,
              onClick: () => onManageEpisode(item),
            }}
            items={[
              ...(item.status === "FAILED"
                ? [
                    {
                      key: "retry",
                      label: "重新转码",
                      icon: RotateCcw,
                      disabled: isBusy,
                      onClick: () => onRetry(item),
                    },
                  ]
                : []),
              {
                key: "delete",
                label: "废弃版本",
                icon: Trash2,
                destructive: true,
                separatorBefore: item.status === "FAILED",
                disabled: !canDelete || isBusy,
                title: canDelete
                  ? undefined
                  : item.active
                    ? "当前生效视频请先在版本抽屉解绑后再废弃"
                    : "转码中的视频不可直接废弃",
                onClick: () => onRequestDelete(item),
              },
            ]}
          />
        );
      },
    },
  ];
}
