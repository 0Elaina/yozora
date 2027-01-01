import type { ColumnDef } from "@tanstack/react-table";
import {
  formatDateTime,
  type ModerableCommentStatus,
  type ModerableDanmakuStatus,
  type ModerableReviewStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { CheckCircle2, Eye, EyeOff, Trash2 } from "lucide-react";
import type { AdminTableFeatures } from "@/components/DataTable";
import { formatUserDisplay } from "../lib/moderation-utils";
import { ModerationStatusBadge } from "./ModerationStatusBadge";

type ModerableStatus =
  ModerableDanmakuStatus | ModerableReviewStatus | ModerableCommentStatus;

/** 复用作者列（点击一键按用户下钻筛选） */
export function createAuthorColumn<
  T extends {
    userId: string;
    username: string | null;
    nickname: string | null;
  },
>(
  header: string,
  onFilterUser: (userId: string) => void,
): ColumnDef<AdminTableFeatures, T> {
  return {
    id: "author",
    header,
    cell: ({ row }) => {
      const item = row.original;
      const user = formatUserDisplay(item.nickname, item.username, item.userId);
      return (
        <button
          type="button"
          onClick={() => onFilterUser(item.userId)}
          className="max-w-40 text-left transition-colors hover:text-primary"
          title={`点击只看 ${user.primary}`}
        >
          <p className="truncate text-sm font-medium">{user.primary}</p>
          <p className="truncate font-mono text-xs text-muted-foreground">
            {user.secondary}
          </p>
        </button>
      );
    },
  };
}

/** 复用治理状态列 */
export function createStatusColumn<T extends { status: ModerableStatus }>(
  kind: "danmaku" | "review" | "comment",
): ColumnDef<AdminTableFeatures, T> {
  return {
    id: "status",
    header: "状态",
    cell: ({ row }) => (
      <ModerationStatusBadge status={row.original.status} kind={kind} />
    ),
  };
}

/** 复用创建时间列 */
export function createCreatedAtColumn<T extends { createdAt: string }>(
  header: string,
): ColumnDef<AdminTableFeatures, T> {
  return {
    id: "createdAt",
    header,
    cell: ({ row }) => (
      <span className="whitespace-nowrap font-mono text-xs text-muted-foreground">
        {formatDateTime(row.original.createdAt)}
      </span>
    ),
  };
}

/** 复用行操作列（可选详情 + 隐藏/屏蔽/恢复 + 删除） */
export function createModerationActionsColumn<
  T extends { status: ModerableStatus },
>(options: {
  restrictStatus: NoInfer<T["status"]>;
  restrictLabel: string;
  isBusy: boolean;
  onViewDetail?: (item: T) => void;
  onToggleStatus: (item: T, nextStatus: T["status"]) => void;
  onRequestDelete: (item: T) => void;
}): ColumnDef<AdminTableFeatures, T> {
  return {
    id: "actions",
    header: () => <span className="block text-right">操作</span>,
    cell: ({ row }) => {
      const item = row.original;
      const isRestricted = item.status === options.restrictStatus;
      return (
        <div className="flex items-center justify-end gap-1">
          {options.onViewDetail && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 px-2 text-xs"
              onClick={() => options.onViewDetail?.(item)}
            >
              <Eye className="mr-1 size-3.5" />
              详情
            </Button>
          )}
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-8 px-2 text-xs"
            disabled={options.isBusy}
            onClick={() =>
              options.onToggleStatus(
                item,
                (isRestricted
                  ? "NORMAL"
                  : options.restrictStatus) as T["status"],
              )
            }
          >
            {isRestricted ? (
              <>
                <CheckCircle2 className="mr-1 size-3.5 text-emerald-600 dark:text-emerald-400" />
                恢复
              </>
            ) : (
              <>
                <EyeOff className="mr-1 size-3.5 text-amber-600 dark:text-amber-400" />
                {options.restrictLabel}
              </>
            )}
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-8 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
            disabled={options.isBusy}
            onClick={() => options.onRequestDelete(item)}
          >
            <Trash2 className="mr-1 size-3.5" />
            删除
          </Button>
        </div>
      );
    },
  };
}
