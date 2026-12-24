import {
  Clapperboard,
  FolderTree,
  LayoutDashboard,
  type LucideIcon,
  MessageSquareMore,
  MessagesSquare,
  RefreshCw,
  SearchCheck,
  Star,
  Tags,
  Tv,
  Users,
} from "lucide-react";

export interface AdminNavItem {
  path: string;
  label: string;
  icon: LucideIcon;
  end?: boolean;
}

export interface AdminNavGroup {
  id: string;
  label: string;
  items: readonly AdminNavItem[];
}

export const ADMIN_NAV_GROUPS: readonly AdminNavGroup[] = [
  {
    id: "overview",
    label: "总览",
    items: [
      {
        path: "/",
        label: "概览",
        icon: LayoutDashboard,
        end: true,
      },
    ],
  },
  {
    id: "content",
    label: "内容管理",
    items: [
      { path: "/animes", label: "番剧管理", icon: Tv },
      { path: "/categories", label: "分类管理", icon: FolderTree },
      { path: "/tags", label: "标签管理", icon: Tags },
      { path: "/anime-sync", label: "外源同步", icon: RefreshCw },
      { path: "/videos", label: "视频转码", icon: Clapperboard },
    ],
  },
  {
    id: "moderation",
    label: "社区治理",
    items: [
      { path: "/danmakus", label: "弹幕治理", icon: MessagesSquare },
      { path: "/reviews", label: "评价治理", icon: Star },
      { path: "/comments", label: "评论治理", icon: MessageSquareMore },
    ],
  },
  {
    id: "operations",
    label: "用户与运维",
    items: [
      { path: "/users", label: "用户管理", icon: Users },
      { path: "/search-ops", label: "搜索与榜单", icon: SearchCheck },
    ],
  },
] as const;

export const ADMIN_NAV_ITEMS: readonly AdminNavItem[] =
  ADMIN_NAV_GROUPS.flatMap((group) => group.items);

/** 按当前路由路径匹配导航分组与条目 */
export function findAdminNavMatch(pathname: string): {
  group: AdminNavGroup;
  item: AdminNavItem;
} | null {
  for (const group of ADMIN_NAV_GROUPS) {
    for (const item of group.items) {
      if (
        item.path === "/" ? pathname === "/" : pathname.startsWith(item.path)
      ) {
        return { group, item };
      }
    }
  }
  return null;
}
