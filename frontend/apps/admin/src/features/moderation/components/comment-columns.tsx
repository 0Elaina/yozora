import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminCommentItem,
  COMMENT_TARGET_TYPE_LABELS,
  type ModerableCommentStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { CornerDownRight, MessageSquare, ThumbsUp } from "lucide-react";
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

export interface CommentColumnHandlers {
  isBusy: boolean;
  onViewDetail: (item: AdminCommentItem) => void;
  onFilterRoot: (rootId: string) => void;
  onFilterAnime: (animeId: string) => void;
  onFilterEpisode: (animeId: string, episodeId: string) => void;
  onFilterUser: (userId: string) => void;
  onToggleStatus: (
    item: AdminCommentItem,
    targetStatus: ModerableCommentStatus,
  ) => void;
  onRequestDelete: (item: AdminCommentItem) => void;
}

export function createCommentColumns(
  handlers: CommentColumnHandlers,
): ColumnDef<AdminTableFeatures, AdminCommentItem>[] {
  return [
    createSelectionColumn<AdminCommentItem>(),
    {
      id: "content",
      header: "评论内容",
      cell: ({ row }) => {
        const item = row.original;
        const isRoot = item.rootId === null;
        return (
          <div className="max-w-md space-y-1.5 py-0.5">
            <div className="flex flex-wrap items-center gap-1.5">
              <Badge
                variant={isRoot ? "default" : "secondary"}
                className="h-5 px-1.5 text-[11px] font-normal"
              >
                {isRoot ? "主楼" : "回复"}
              </Badge>
              {!isRoot && item.replyToNickname && (
                <span className="inline-flex items-center gap-0.5 text-xs text-muted-foreground">
                  <CornerDownRight className="size-3" />@{item.replyToNickname}
                </span>
              )}
              {isRoot && (
                <button
                  type="button"
                  onClick={() => handlers.onFilterRoot(item.id)}
                  className="inline-flex items-center gap-1 rounded-md px-1.5 py-0.5 font-mono text-[11px] text-muted-foreground transition-colors hover:bg-accent hover:text-primary"
                  title="点击查看该主楼下的全部回复"
                >
                  <MessageSquare className="size-3" />
                  {item.replyCount}
                </button>
              )}
              <span className="inline-flex items-center gap-1 font-mono text-[11px] text-muted-foreground">
                <ThumbsUp className="size-3" />
                {item.likeCount}
              </span>
            </div>

            <button
              type="button"
              onClick={() => handlers.onViewDetail(item)}
              className="line-clamp-2 block text-left text-sm leading-relaxed text-foreground transition-colors hover:text-primary"
              title="点击查看完整评论内容"
            >
              {item.content}
            </button>
          </div>
        );
      },
    },
    {
      id: "target",
      header: "挂载目标",
      cell: ({ row }) => {
        const item = row.original;
        const animeLabel = formatAnimeDisplay(item.animeTitle, item.animeId);
        const episodeLabel =
          item.targetType === "EPISODE"
            ? formatEpisodeDisplay(
                item.episodeType,
                item.episodeNumber,
                item.episodeTitle,
                item.targetId,
              )
            : null;
        return (
          <div className="max-w-52 space-y-0.5">
            <Badge
              variant="outline"
              className="h-5 shrink-0 px-1.5 text-[10px] font-normal"
            >
              {COMMENT_TARGET_TYPE_LABELS[item.targetType]}
            </Badge>
            <button
              type="button"
              onClick={() => handlers.onFilterAnime(item.animeId)}
              className="block max-w-full truncate text-left text-sm font-medium text-foreground transition-colors hover:text-primary"
              title={`点击筛选番剧：${animeLabel}`}
            >
              {animeLabel}
            </button>
            {episodeLabel && (
              <button
                type="button"
                onClick={() =>
                  handlers.onFilterEpisode(item.animeId, item.targetId)
                }
                className="block max-w-full truncate text-left text-xs text-muted-foreground transition-colors hover:text-primary"
                title={`点击筛选分集：${episodeLabel}`}
              >
                {episodeLabel}
              </button>
            )}
          </div>
        );
      },
    },
    createAuthorColumn("发表用户", handlers.onFilterUser),
    createStatusColumn("comment"),
    createCreatedAtColumn("发表时间"),
    createModerationActionsColumn({
      restrictStatus: "BLOCKED",
      restrictLabel: "屏蔽",
      isBusy: handlers.isBusy,
      onViewDetail: handlers.onViewDetail,
      onToggleStatus: handlers.onToggleStatus,
      onRequestDelete: handlers.onRequestDelete,
    }),
  ];
}
