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
  eyebrow: string;
  description: string;
  end?: boolean;
}

export interface AdminNavGroup {
  id: string;
  label: string;
  code: string;
  items: readonly AdminNavItem[];
}

export const ADMIN_NAV_GROUPS: readonly AdminNavGroup[] = [
  {
    id: "overview",
    label: "总览",
    code: "OVERVIEW",
    items: [
      {
        path: "/",
        label: "概览仪表盘",
        icon: LayoutDashboard,
        eyebrow: "DASHBOARD · UPCOMING",
        description:
          "将汇总用户注册趋势、番剧与分集转码积压、文件存储占用、社区互动趋势、ES 索引状态与热门榜单概览。",
        end: true,
      },
    ],
  },
  {
    id: "content",
    label: "内容编排",
    code: "CONTENT",
    items: [
      {
        path: "/animes",
        label: "番剧管理",
        icon: Tv,
        eyebrow: "ANIME CATALOG · UPCOMING",
        description:
          "管理番剧基础资料、封面头图直传、上下架状态切换、标签关联及分集排期维护。",
      },
      {
        path: "/categories",
        label: "分类管理",
        icon: FolderTree,
        eyebrow: "TAXONOMY · UPCOMING",
        description: "维护番剧主分类字典、排序权重与启用状态。",
      },
      {
        path: "/tags",
        label: "标签管理",
        icon: Tags,
        eyebrow: "TAXONOMY · UPCOMING",
        description: "维护番剧多维标签字典与外源导入标签去噪复用映射。",
      },
      {
        path: "/anime-sync",
        label: "外源同步",
        icon: RefreshCw,
        eyebrow: "BANGUMI SYNC · UPCOMING",
        description:
          "检索 Bangumi 词条与当季放送表预览、单部/顺序批量导入草稿、管理外源映射绑定与增量追更。",
      },
      {
        path: "/videos",
        label: "视频转码",
        icon: Clapperboard,
        eyebrow: "MEDIA PIPELINE · UPCOMING",
        description:
          "分片直传私有原片、触发异步多清晰度 HLS 转码、查看全站任务状态、失败就地重试与播放源切换。",
      },
    ],
  },
  {
    id: "moderation",
    label: "社区治理",
    code: "MODERATION",
    items: [
      {
        path: "/danmakus",
        label: "弹幕治理",
        icon: MessagesSquare,
        eyebrow: "MODERATION · UPCOMING",
        description:
          "按番剧、分集、用户、状态与时间范围检索点播弹幕，支持批量隐藏/恢复与逻辑删除。",
      },
      {
        path: "/reviews",
        label: "评价治理",
        icon: Star,
        eyebrow: "MODERATION · UPCOMING",
        description:
          "检索用户评分与短评，支持单条及批量屏蔽/恢复（自动联动评分均分重算）与逻辑删除。",
      },
      {
        path: "/comments",
        label: "评论治理",
        icon: MessageSquareMore,
        eyebrow: "MODERATION · UPCOMING",
        description:
          "检索番剧讨论区与分集两级楼中楼评论，支持主楼屏蔽整楼无损隐藏恢复与级联逻辑删除。",
      },
    ],
  },
  {
    id: "operations",
    label: "用户与运维",
    code: "OPERATIONS",
    items: [
      {
        path: "/users",
        label: "用户管理",
        icon: Users,
        eyebrow: "USER GOVERNANCE · UPCOMING",
        description:
          "分页检索普通用户账号、查看完整资料详情，并执行单条或批量封禁/解封（同事务吊销活跃会话）。",
      },
      {
        path: "/search-ops",
        label: "搜索与榜单",
        icon: SearchCheck,
        eyebrow: "SEARCH & RANKING · UPCOMING",
        description:
          "查看番剧 ES 索引别名与重建进度、触发零停机全量重建、按 ID 手动同步及 O(1) 刷新排行榜缓存。",
      },
    ],
  },
] as const;

export const ADMIN_NAV_ITEMS: readonly AdminNavItem[] =
  ADMIN_NAV_GROUPS.flatMap((group) => group.items);

/** 按当前路由路径匹配导航分组与条目，供面包屑与标题使用 */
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
