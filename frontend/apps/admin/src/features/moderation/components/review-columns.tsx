import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminReviewItem,
  formatDateTime,
  type ModerableReviewStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  CheckCircle2,
  Eye,
  EyeOff,
  Star,
  ThumbsUp,
  Trash2,
} from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { formatAnimeDisplay, formatUserDisplay } from "../lib/moderation-utils";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

export interface ReviewColumnHandlers {
  isBusy: boolean;
  onViewDetail: (item: AdminReviewItem) => void;
  onFilterAnime: (animeId: string, animeTitle: string | null) => void;
  onFilterUser: (userId: string, label: string) => void;
  onToggleStatus: (
    item: AdminReviewItem,
    targetStatus: ModerableReviewStatus,
  ) => void;
  onRequestDelete: (item: AdminReviewItem) => void;
}

export function createReviewColumns(
  handlers: ReviewColumnHandlers,
): ColumnDef<AdminTableFeatures, AdminReviewItem>[] {
  return [
    createSelectionColumn<AdminReviewItem>(),
    {
      id: "review",
      header: "评分与短评",
      cell: ({ row }) => {
        const item = row.original;
        return (
          <div className="max-w-md space-y-1.5 py-0.5">
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1 rounded-md border border-amber-500/30 bg-amber-500/10 px-1.5 py-0.5 font-mono text-xs font-semibold text-amber-700 dark:text-amber-300">
                <Star className="size-3 fill-current" />
                {item.score}
              </span>
              {!item.content && (
                <Badge
                  variant="secondary"
                  className="h-5 px-1.5 text-[11px] font-normal"
                >
                  仅打分
                </Badge>
              )}
              <span className="inline-flex items-center gap-1 font-mono text-xs text-muted-foreground">
                <ThumbsUp className="size-3" />
                {item.likeCount}
              </span>
            </div>
            {item.content ? (
              <button
                type="button"
                onClick={() => handlers.onViewDetail(item)}
                className="line-clamp-2 block text-left text-sm leading-relaxed text-foreground transition-colors hover:text-primary"
                title="点击查看完整短评"
              >
                {item.content}
              </button>
            ) : (
              <p className="text-xs text-muted-foreground">无短评正文</p>
            )}
          </div>
        );
      },
    },
    {
      id: "anime",
      header: "所属番剧",
      cell: ({ row }) => {
        const item = row.original;
        const animeLabel = formatAnimeDisplay(item.animeTitle, item.animeId);
        return (
          <button
            type="button"
            onClick={() =>
              handlers.onFilterAnime(item.animeId, item.animeTitle)
            }
            className="max-w-48 truncate text-left text-sm font-medium text-foreground transition-colors hover:text-primary"
            title={`点击筛选番剧：${animeLabel}`}
          >
            {animeLabel}
          </button>
        );
      },
    },
    {
      id: "author",
      header: "评价用户",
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
            title={`点击筛选该用户的评价 (${user.primary})`}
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
        <ModerationStatusBadge status={row.original.status} kind="review" />
      ),
    },
    {
      id: "createdAt",
      header: "创建时间",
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
