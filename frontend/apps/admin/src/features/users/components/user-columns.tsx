import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminUserListItem,
  formatDateTime,
  getAvatarFallback,
  type ManageableAccountStatus,
} from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { Button } from "@yozora/ui/components/button";
import { Ban, CheckCircle2, Eye } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { UserStatusBadge } from "./UserDetailSheet";

export interface UserColumnsCallbacks {
  onViewDetail: (userId: string) => void;
  onRequestStatus: (
    userId: string,
    nickname: string,
    targetStatus: ManageableAccountStatus,
  ) => void;
}

export function createUserColumns({
  onViewDetail,
  onRequestStatus,
}: UserColumnsCallbacks): ColumnDef<AdminTableFeatures, AdminUserListItem>[] {
  return [
    createSelectionColumn<AdminUserListItem>(),
    {
      id: "user",
      header: "用户",
      cell: ({ row }) => {
        const user = row.original;
        return (
          <div className="flex items-center gap-3">
            <Avatar className="size-8">
              <AvatarImage
                src={user.avatarUrl ?? undefined}
                alt={user.nickname}
              />
              <AvatarFallback className="bg-primary/12 text-xs font-semibold text-primary">
                {getAvatarFallback(user.nickname)}
              </AvatarFallback>
            </Avatar>
            <div className="min-w-0">
              <p className="truncate text-sm font-medium text-foreground">
                {user.nickname}
              </p>
              <p className="truncate font-mono text-xs text-muted-foreground">
                @{user.username}
              </p>
            </div>
          </div>
        );
      },
    },
    {
      accessorKey: "email",
      header: "邮箱",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {row.original.email ?? "未绑定"}
        </span>
      ),
    },
    {
      accessorKey: "status",
      header: "状态",
      cell: ({ row }) => <UserStatusBadge status={row.original.status} />,
    },
    {
      accessorKey: "lastLoginAt",
      header: "最近登录",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {formatDateTime(row.original.lastLoginAt)}
        </span>
      ),
    },
    {
      accessorKey: "createdAt",
      header: "注册时间",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {formatDateTime(row.original.createdAt)}
        </span>
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const user = row.original;
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={() => onViewDetail(user.id)}
            >
              <Eye className="mr-1 size-3.5" />
              详情
            </Button>
            {user.status === "ACTIVE" ? (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="text-destructive hover:text-destructive"
                onClick={() =>
                  onRequestStatus(user.id, user.nickname, "BANNED")
                }
              >
                <Ban className="mr-1 size-3.5" />
                封禁
              </Button>
            ) : (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() =>
                  onRequestStatus(user.id, user.nickname, "ACTIVE")
                }
              >
                <CheckCircle2 className="mr-1 size-3.5" />
                {user.status === "BANNED" ? "解封" : "恢复"}
              </Button>
            )}
          </div>
        );
      },
    },
  ];
}
