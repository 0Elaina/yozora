import type { ColumnDef } from "@tanstack/react-table";
import type { AdminReviewItem, ModerableReviewStatus } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Star, ThumbsUp } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { formatAnimeDisplay } from "../lib/moderation-utils";
import {
  createAuthorColumn,
  createCreatedAtColumn,
  createModerationActionsColumn,
  createStatusColumn,
} from "./moderation-columns";

export interface ReviewColumnHandlers {
  isBusy: boolean;
  onViewDetail: (item: AdminReviewItem) => void;
  onFilterAnime: (animeId: string) => void;
  onFilterUser: (userId: string) => void;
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
            onClick={() => handlers.onFilterAnime(item.animeId)}
            className="max-w-48 truncate text-left text-sm font-medium text-foreground transition-colors hover:text-primary"
            title={`点击筛选番剧：${animeLabel}`}
          >
            {animeLabel}
          </button>
        );
      },
    },
    createAuthorColumn("评价用户", handlers.onFilterUser),
    createStatusColumn("review"),
    createCreatedAtColumn("创建时间"),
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
