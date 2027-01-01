import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminDanmakuItem,
  DANMAKU_MODE_LABELS,
  formatDuration,
  type ModerableDanmakuStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Clock } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import {
  formatAnimeDisplay,
  formatEpisodeDisplay,
} from "../lib/moderation-utils";
import {
  createAuthorColumn,
  createCreatedAtColumn,
  createModerationActionsColumn,
  createStatusColumn,
} from "./moderation-columns";

export interface DanmakuColumnHandlers {
  isBusy: boolean;
  onFilterAnime: (animeId: string) => void;
  onFilterEpisode: (animeId: string, episodeId: string) => void;
  onFilterUser: (userId: string) => void;
  onToggleStatus: (
    item: AdminDanmakuItem,
    targetStatus: ModerableDanmakuStatus,
  ) => void;
  onRequestDelete: (item: AdminDanmakuItem) => void;
}

export function createDanmakuColumns(
  handlers: DanmakuColumnHandlers,
): ColumnDef<AdminTableFeatures, AdminDanmakuItem>[] {
  return [
    createSelectionColumn<AdminDanmakuItem>(),
    {
      id: "content",
      header: "弹幕内容",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="max-w-md space-y-1.5 py-0.5">
            <p className="break-words text-sm leading-relaxed text-foreground">
              {item.content}
            </p>
            <div className="flex flex-wrap items-center gap-1.5 text-[11px] text-muted-foreground">
              <span className="inline-flex items-center gap-1 rounded-md bg-muted/70 px-1.5 py-0.5 font-mono">
                <Clock className="size-3" />
                {formatDuration(Math.floor(item.timeMs / 1000))}
              </span>
              <Badge
                variant="secondary"
                className="h-5 px-1.5 text-[11px] font-normal"
              >
                {DANMAKU_MODE_LABELS[item.mode]}
              </Badge>
              <span className="inline-flex items-center gap-1 rounded-md border border-border/70 bg-background/70 px-1.5 py-0.5 font-mono">
                <span
                  className="size-2.5 rounded-full border border-border/80"
                  style={{ backgroundColor: item.color }}
                />
                {item.color}
              </span>
            </div>
          </div>
        );
      },
    },
    {
      id: "target",
      header: "所属番剧 / 分集",
      cell: ({ row }) => {
        const item = row.original;
        const animeLabel = formatAnimeDisplay(item.animeTitle, item.animeId);
        const episodeLabel = formatEpisodeDisplay(
          item.episodeType,
          item.episodeNumber,
          item.episodeTitle,
          item.episodeId,
        );
        return (
          <div className="max-w-56 space-y-0.5">
            <button
              type="button"
              onClick={() => handlers.onFilterAnime(item.animeId)}
              className="block max-w-full truncate text-left text-sm font-medium text-foreground transition-colors hover:text-primary"
              title={`点击筛选番剧：${animeLabel}`}
            >
              {animeLabel}
            </button>
            <button
              type="button"
              onClick={() =>
                handlers.onFilterEpisode(item.animeId, item.episodeId)
              }
              className="block max-w-full truncate text-left text-xs text-muted-foreground transition-colors hover:text-primary"
              title={`点击筛选分集：${episodeLabel}`}
            >
              {episodeLabel}
            </button>
          </div>
        );
      },
    },
    createAuthorColumn("发送者", handlers.onFilterUser),
    createStatusColumn("danmaku"),
    createCreatedAtColumn("发送时间"),
    createModerationActionsColumn({
      restrictStatus: "HIDDEN",
      restrictLabel: "隐藏",
      isBusy: handlers.isBusy,
      onToggleStatus: handlers.onToggleStatus,
      onRequestDelete: handlers.onRequestDelete,
    }),
  ];
}
