import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminDanmakuItem,
  DANMAKU_MODE_LABELS,
  formatDateTime,
  formatDuration,
  type ModerableDanmakuStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { CheckCircle2, Clock, EyeOff, Trash2 } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import {
  formatAnimeDisplay,
  formatEpisodeDisplay,
  formatUserDisplay,
} from "../lib/moderation-utils";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

export interface DanmakuColumnHandlers {
  isBusy: boolean;
  onFilterAnime: (animeId: string, animeTitle: string | null) => void;
  onFilterEpisode: (
    animeId: string,
    animeTitle: string | null,
    episodeId: string,
  ) => void;
  onFilterUser: (userId: string, label: string) => void;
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
        const timeText = formatDuration(Math.floor(item.timeMs / 1000));
        return (
          <div className="max-w-md space-y-1.5 py-0.5">
            <p className="break-words text-sm leading-relaxed text-foreground">
              {item.content}
            </p>
            <div className="flex flex-wrap items-center gap-1.5 text-[11px] text-muted-foreground">
              <span className="inline-flex items-center gap-1 rounded-md bg-muted/70 px-1.5 py-0.5 font-mono">
                <Clock className="size-3" />
                {timeText}
              </span>
              <Badge
                variant="secondary"
                className="h-5 px-1.5 text-[11px] font-normal"
              >
                {DANMAKU_MODE_LABELS[item.mode]}
              </Badge>
              <span
                className="inline-flex items-center gap-1 rounded-md border border-border/70 bg-background/70 px-1.5 py-0.5 font-mono"
                title={`弹幕颜色 ${item.color}`}
              >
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
              onClick={() =>
                handlers.onFilterAnime(item.animeId, item.animeTitle)
              }
              className="block max-w-full truncate text-left text-sm font-medium text-foreground transition-colors hover:text-primary"
              title={`点击筛选番剧：${animeLabel}`}
            >
              {animeLabel}
            </button>
            <button
              type="button"
              onClick={() =>
                handlers.onFilterEpisode(
                  item.animeId,
                  item.animeTitle,
                  item.episodeId,
                )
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
    {
      id: "author",
      header: "发送者",
      cell: ({ row }) => {
        const item = row.original;
        const user = formatUserDisplay(
          item.nickname,
          item.username,
          item.userId,
        );
        const filterLabel = item.nickname
          ? `${item.nickname}${item.username ? ` (@${item.username})` : ""}`
          : user.primary;
        return (
          <button
            type="button"
            onClick={() => handlers.onFilterUser(item.userId, filterLabel)}
            className="max-w-40 text-left transition-colors hover:text-primary"
            title={`点击筛选该用户的弹幕 (${user.primary})`}
          >
            <p className="truncate text-sm font-medium">{user.primary}</p>
            <p className="truncate font-mono text-xs text-muted-foreground">
              {user.secondary}
            </p>
          </button>
        );
      },
    },
    {
      id: "status",
      header: "状态",
      cell: ({ row }) => (
        <ModerationStatusBadge status={row.original.status} kind="danmaku" />
      ),
    },
    {
      id: "createdAt",
      header: "发送时间",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-xs text-muted-foreground">
          {formatDateTime(row.original.createdAt)}
        </span>
      ),
    },
    {
      id: "actions",
      header: () => <span className="block text-right">操作</span>,
      cell: ({ row }) => {
        const item = row.original;
        const isHidden = item.status === "HIDDEN";
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2.5 text-xs"
              disabled={handlers.isBusy}
              onClick={() =>
                handlers.onToggleStatus(item, isHidden ? "NORMAL" : "HIDDEN")
              }
            >
              {isHidden ? (
                <>
                  <CheckCircle2 className="mr-1 size-3.5 text-emerald-600 dark:text-emerald-400" />
                  恢复
                </>
              ) : (
                <>
                  <EyeOff className="mr-1 size-3.5 text-amber-600 dark:text-amber-400" />
                  隐藏
                </>
              )}
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2.5 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
              disabled={handlers.isBusy}
              onClick={() => handlers.onRequestDelete(item)}
            >
              <Trash2 className="mr-1 size-3.5" />
              删除
            </Button>
          </div>
        );
      },
    },
  ];
}
