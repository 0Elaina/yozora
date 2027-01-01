import type { ColumnDef } from "@tanstack/react-table";
import {
  formatDateTime,
  type ModerableCommentStatus,
  type ModerableDanmakuStatus,
  type ModerableReviewStatus,
} from "@yozora/shared";
import { CheckCircle2, EyeOff, Trash2 } from "lucide-react";
import type { AdminTableFeatures } from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";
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
      <div className="whitespace-nowrap">
        <ModerationStatusBadge status={row.original.status} kind={kind} />
      </div>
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
      <span className="whitespace-nowrap font-mono text-[13px] text-muted-foreground">
        {formatDateTime(row.original.createdAt)}
      </span>
    ),
  };
}

/** 复用行操作列（主操作按钮 +「⋯」菜单收口治理与删除） */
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
      const toggleLabel = isRestricted ? "恢复" : options.restrictLabel;
      const nextStatus = (
        isRestricted ? "NORMAL" : options.restrictStatus
      ) as T["status"];

      if (options.onViewDetail) {
        return (
          <RowActionsMenu
            primary={{
              label: "详情",
              onClick: () => options.onViewDetail?.(item),
            }}
            items={[
              {
                key: "toggle",
                label: toggleLabel,
                icon: isRestricted ? CheckCircle2 : EyeOff,
                disabled: options.isBusy,
                onClick: () => options.onToggleStatus(item, nextStatus),
              },
              {
                key: "delete",
                label: "删除",
                icon: Trash2,
                destructive: true,
                separatorBefore: true,
                disabled: options.isBusy,
                onClick: () => options.onRequestDelete(item),
              },
            ]}
          />
        );
      }

      return (
        <RowActionsMenu
          primary={{
            label: toggleLabel,
            disabled: options.isBusy,
            onClick: () => options.onToggleStatus(item, nextStatus),
          }}
          items={[
            {
              key: "delete",
              label: "删除",
              icon: Trash2,
              destructive: true,
              disabled: options.isBusy,
              onClick: () => options.onRequestDelete(item),
            },
          ]}
        />
      );
    },
  };
}
