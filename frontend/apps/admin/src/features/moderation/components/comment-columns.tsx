import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminCommentItem,
  COMMENT_TARGET_TYPE_LABELS,
  formatDateTime,
  type ModerableCommentStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  CheckCircle2,
  CornerDownRight,
  Eye,
  EyeOff,
  MessageSquare,
  ThumbsUp,
  Trash2,
} from "lucide-react";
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

export interface CommentColumnHandlers {
  isBusy: boolean;
  onViewDetail: (item: AdminCommentItem) => void;
  onFilterRoot: (rootId: string) => void;
  onFilterAnime: (animeId: string, animeTitle: string | null) => void;
  onFilterEpisode: (
    animeId: string,
    animeTitle: string | null,
    episodeId: string,
  ) => void;
  onFilterUser: (userId: string, label: string) => void;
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
        const isEpisode = item.targetType === "EPISODE";
        const episodeLabel = isEpisode
          ? formatEpisodeDisplay(
              item.episodeType,
              item.episodeNumber,
              item.episodeTitle,
              item.targetId,
            )
          : null;

        return (
          <div className="max-w-52 space-y-0.5">
            <div className="flex items-center gap-1.5">
              <Badge
                variant="outline"
                className="h-5 shrink-0 px-1.5 text-[10px] font-normal"
              >
                {COMMENT_TARGET_TYPE_LABELS[item.targetType]}
              </Badge>
            </div>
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
            {episodeLabel && (
              <button
                type="button"
                onClick={() =>
                  handlers.onFilterEpisode(
                    item.animeId,
                    item.animeTitle,
                    item.targetId,
                  )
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
    {
      id: "author",
      header: "发表用户",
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
            title={`点击筛选该用户的评论 (${user.primary})`}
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
        <ModerationStatusBadge status={row.original.status} kind="comment" />
      ),
    },
    {
      id: "createdAt",
      header: "发表时间",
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
        const isBlocked = item.status === "BLOCKED";
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2 text-xs"
              onClick={() => handlers.onViewDetail(item)}
            >
              <Eye className="mr-1 size-3.5" />
              详情
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2 text-xs"
              disabled={handlers.isBusy}
              onClick={() =>
                handlers.onToggleStatus(item, isBlocked ? "NORMAL" : "BLOCKED")
              }
            >
              {isBlocked ? (
                <>
                  <CheckCircle2 className="mr-1 size-3.5 text-emerald-600 dark:text-emerald-400" />
                  恢复
                </>
              ) : (
                <>
                  <EyeOff className="mr-1 size-3.5 text-amber-600 dark:text-amber-400" />
                  屏蔽
                </>
              )}
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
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
