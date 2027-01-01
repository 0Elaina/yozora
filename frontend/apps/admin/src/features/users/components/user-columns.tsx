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
import { Ban, CheckCircle2 } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";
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
        <span className="font-mono text-[13px] text-muted-foreground">
          {row.original.email ?? "未绑定"}
        </span>
      ),
    },
    {
      accessorKey: "status",
      header: "状态",
      cell: ({ row }) => (
        <div className="whitespace-nowrap">
          <UserStatusBadge status={row.original.status} />
        </div>
      ),
    },
    {
      accessorKey: "lastLoginAt",
      header: "最近登录",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-[13px] text-muted-foreground">
          {formatDateTime(row.original.lastLoginAt)}
        </span>
      ),
    },
    {
      accessorKey: "createdAt",
      header: "注册时间",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-[13px] text-muted-foreground">
          {formatDateTime(row.original.createdAt)}
        </span>
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const user = row.original;
        const isActive = user.status === "ACTIVE";
        return (
          <RowActionsMenu
            primary={{
              label: "详情",
              onClick: () => onViewDetail(user.id),
            }}
            items={[
              {
                key: "status",
                label: isActive
                  ? "封禁账号"
                  : user.status === "BANNED"
                    ? "解封账号"
                    : "恢复正常",
                icon: isActive ? Ban : CheckCircle2,
                destructive: isActive,
                onClick: () =>
                  onRequestStatus(
                    user.id,
                    user.nickname,
                    isActive ? "BANNED" : "ACTIVE",
                  ),
              },
            ]}
          />
        );
      },
    },
  ];
}
