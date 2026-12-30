import { getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { cn } from "@yozora/ui/lib/utils";
import { Bookmark, History, ShieldCheck, User } from "lucide-react";
import { NavLink, Outlet } from "react-router";
import { useWebAuth } from "@/lib/client";

const USER_CENTER_NAV = [
  { to: "/me/profile", label: "个人资料", icon: User },
  { to: "/me/security", label: "账号安全", icon: ShieldCheck },
  { to: "/me/favorites", label: "收藏", icon: Bookmark },
  { to: "/me/history", label: "观看历史", icon: History },
] as const;

export function UserCenterLayout() {
  const account = useWebAuth((state) => state.account);

  return (
    <div className="grid gap-6 md:grid-cols-[220px_minmax(0,1fr)] md:items-start">
      <aside className="yozora-surface rounded-2xl p-4">
        {account && (
          <div className="mb-4 flex items-center gap-3 border-b border-border/60 pb-4">
            <Avatar className="size-10">
              <AvatarImage
                src={account.avatarUrl ?? undefined}
                alt={account.nickname}
              />
              <AvatarFallback className="bg-primary/15 text-sm font-semibold text-primary">
                {getAvatarFallback(account.nickname)}
              </AvatarFallback>
            </Avatar>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold text-foreground">
                {account.nickname}
              </p>
              <p className="truncate font-mono text-xs text-muted-foreground">
                {account.email ?? `@${account.username}`}
              </p>
            </div>
          </div>
        )}

        <nav
          aria-label="个人中心导航"
          className="flex gap-1 overflow-x-auto md:flex-col"
        >
          {USER_CENTER_NAV.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                cn(
                  "flex shrink-0 items-center gap-2.5 rounded-xl px-3 py-2 text-sm font-medium transition-colors",
                  isActive
                    ? "bg-primary/12 text-primary"
                    : "text-muted-foreground hover:bg-muted/70 hover:text-foreground",
                )
              }
            >
              <Icon className="size-4 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
      </aside>

      <div className="min-w-0">
        <Outlet />
      </div>
    </div>
  );
}
