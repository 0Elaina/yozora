import { type AdminUserListItem, getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { User } from "lucide-react";
import { adminUserApi } from "@/lib/client";
import { AsyncEntityCombobox } from "./AsyncEntityCombobox";

export interface UserComboboxProps {
  value?: string;
  onChange: (userId: string | null) => void;
  placeholder?: string;
  disabled?: boolean;
  className?: string;
}

/** 管理端用户异步搜索选择器 */
export function UserCombobox({
  value,
  onChange,
  placeholder = "按用户筛选",
  disabled,
  className,
}: UserComboboxProps) {
  return (
    <AsyncEntityCombobox<AdminUserListItem>
      value={value}
      onChange={onChange}
      queryKeyPrefix="users"
      searchEntities={async (keyword) => {
        const res = await adminUserApi.pageUsers({
          page: 1,
          size: 12,
          keyword: keyword || undefined,
        });
        return res.items;
      }}
      fetchEntityLabel={async (id) => {
        const user = await adminUserApi.getUserDetail(id);
        return `${user.nickname} (@${user.username})`;
      }}
      getEntityLabel={(user) => `${user.nickname} (@${user.username})`}
      icon={<User className="size-3.5 shrink-0 text-muted-foreground" />}
      placeholder={placeholder}
      searchPlaceholder="搜索昵称、用户名、邮箱或用户 ID..."
      emptyText="未找到匹配的用户"
      groupHeading="普通用户"
      fallbackPrefix="用户"
      clearAriaLabel="清除用户筛选"
      disabled={disabled}
      className={className}
      renderOption={(user) => (
        <div className="flex min-w-0 flex-1 items-center gap-2.5">
          <Avatar className="size-7 shrink-0">
            <AvatarImage
              src={user.avatarUrl ?? undefined}
              alt={user.nickname}
            />
            <AvatarFallback className="bg-primary/12 text-[11px] font-medium text-primary">
              {getAvatarFallback(user.nickname)}
            </AvatarFallback>
          </Avatar>
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-medium">{user.nickname}</p>
            <p className="truncate font-mono text-[11px] text-muted-foreground">
              @{user.username} · #{user.id}
            </p>
          </div>
        </div>
      )}
    />
  );
}
