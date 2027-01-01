import { useMutation } from "@tanstack/react-query";
import { getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@yozora/ui/components/dropdown-menu";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@yozora/ui/components/sheet";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@yozora/ui/components/tooltip";
import { cn } from "@yozora/ui/lib/utils";
import {
  Check,
  ChevronDown,
  ChevronRight,
  KeyRound,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
} from "lucide-react";
import { MotionConfig, motion } from "motion/react";
import { useState } from "react";
import { Link, Outlet, useLocation } from "react-router";
import { toast } from "sonner";
import { ChangePasswordDialog } from "@/features/auth/ChangePasswordDialog";
import {
  adminAuthApi,
  adminAuthStore,
  adminQueryClient,
  useAdminAuth,
} from "@/lib/client";
import { ADMIN_NAV_GROUPS, findAdminNavMatch } from "./nav-config";

function SidebarNav({
  collapsed,
  pathname,
  onNavigate,
}: {
  collapsed: boolean;
  pathname: string;
  onNavigate?: () => void;
}) {
  return (
    <nav
      aria-label="管理端导航"
      className={cn(
        "flex-1 overflow-y-auto py-3",
        collapsed ? "space-y-1 px-2" : "space-y-5 px-3",
      )}
    >
      {ADMIN_NAV_GROUPS.map((group, groupIndex) => (
        <div
          key={group.id}
          className={cn(collapsed ? "space-y-1" : "space-y-0.5")}
        >
          {!collapsed ? (
            <div className="px-2.5 pb-1.5 text-xs font-medium text-muted-foreground/80">
              {group.label}
            </div>
          ) : groupIndex > 0 ? (
            <div className="mx-auto my-2.5 h-px w-6 bg-border/75" />
          ) : null}

          {group.items.map(({ path, label, icon: Icon, end }) => {
            const isActive = end
              ? pathname === path
              : pathname === path || pathname.startsWith(`${path}/`);

            const navLink = (
              <Link
                key={path}
                to={path}
                onClick={onNavigate}
                aria-label={collapsed ? label : undefined}
                aria-current={isActive ? "page" : undefined}
                className={cn(
                  "relative flex items-center text-sm font-medium transition-colors",
                  collapsed
                    ? "mx-auto size-10 justify-center rounded-xl"
                    : "gap-2.5 rounded-xl px-2.5 py-2",
                  isActive
                    ? "text-foreground"
                    : "text-muted-foreground hover:bg-foreground/[0.06] hover:text-foreground",
                )}
              >
                {isActive && (
                  <motion.span
                    layoutId="admin-nav-active"
                    transition={{
                      type: "spring",
                      stiffness: 460,
                      damping: 36,
                    }}
                    className="absolute inset-0 rounded-xl bg-card shadow-xs ring-1 ring-border/80"
                  />
                )}
                <Icon
                  className={cn(
                    "relative z-10 shrink-0 transition-colors",
                    collapsed ? "size-[18px]" : "size-4",
                    isActive && "text-primary",
                  )}
                />
                {!collapsed && (
                  <span className="relative z-10 truncate">{label}</span>
                )}
              </Link>
            );

            if (!collapsed) {
              return navLink;
            }

            return (
              <Tooltip key={path} delayDuration={100}>
                <TooltipTrigger asChild>{navLink}</TooltipTrigger>
                <TooltipContent side="right" sideOffset={10}>
                  {label}
                </TooltipContent>
              </Tooltip>
            );
          })}
        </div>
      ))}
    </nav>
  );
}

function getAdminRouteTransitionKey(pathname: string): string {
  const workspaceMatch = /^\/animes\/([^/]+)(?:\/|$)/.exec(pathname);
  if (workspaceMatch && workspaceMatch[1] !== "new") {
    return `/animes/${workspaceMatch[1]}`;
  }
  return pathname;
}

/** 一体化内嵌工作台布局（无硬框线分割，侧栏融入柔和底壳，主内容区圆角内嵌） */
export function AdminLayout() {
  const location = useLocation();
  const routeTransitionKey = getAdminRouteTransitionKey(location.pathname);
  const account = useAdminAuth((state) => state.account);
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [passwordDialogOpen, setPasswordDialogOpen] = useState(false);

  const match = findAdminNavMatch(location.pathname);

  const logoutMutation = useMutation({
    meta: { silentError: true },
    mutationFn: () => adminAuthApi.logout(),
    onSuccess() {
      adminAuthStore.getState().clearSession(true);
      adminQueryClient.clear();
      toast.success("已退出登录");
    },
    onError() {
      toast.error("退出失败，当前会话可能仍有效，请重试");
    },
  });

  return (
    <MotionConfig reducedMotion="user">
      <div className="flex min-h-screen bg-[oklch(0.942_0.011_260)] text-foreground dark:bg-[oklch(0.102_0.02_266)]">
        {/* 左侧无缝融入底壳的固定侧栏 */}
        <aside
          className={cn(
            "sticky top-0 hidden h-screen shrink-0 flex-col transition-[width] duration-200 lg:flex",
            collapsed ? "w-[72px]" : "w-58",
          )}
        >
          <div
            className={cn(
              "flex h-15 shrink-0 items-center px-5",
              collapsed && "justify-center px-0",
            )}
          >
            <Link
              to="/"
              aria-label="返回管理端首页"
              className="flex items-center justify-center rounded-xl p-1.5 transition-opacity hover:opacity-80"
            >
              <BrandLogo badge="Admin" compact={collapsed} />
            </Link>
          </div>

          <SidebarNav collapsed={collapsed} pathname={location.pathname} />
        </aside>

        {/* 右侧圆角内嵌主工作台 */}
        <div className="flex min-w-0 flex-1 flex-col lg:py-2.5 lg:pr-2.5">
          <div className="admin-canvas flex min-h-screen flex-1 flex-col lg:min-h-0 lg:overflow-hidden lg:rounded-2xl lg:shadow-[0_4px_24px_-12px_rgb(15_23_42/0.12)] lg:ring-1 lg:ring-border/75">
            <header className="sticky top-0 z-30 flex h-14 items-center justify-between gap-4 border-b border-border/55 bg-background/72 px-4 backdrop-blur-md sm:px-6">
              <div className="flex items-center gap-2">
                <Button
                  variant="ghost"
                  size="icon"
                  aria-label={collapsed ? "展开侧边栏" : "收起侧边栏"}
                  onClick={() => setCollapsed((prev) => !prev)}
                  className="hidden text-muted-foreground hover:text-foreground lg:inline-flex"
                >
                  {collapsed ? (
                    <PanelLeftOpen className="size-4" />
                  ) : (
                    <PanelLeftClose className="size-4" />
                  )}
                </Button>

                <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
                  <SheetTrigger asChild>
                    <Button
                      variant="ghost"
                      size="icon"
                      aria-label="打开菜单"
                      className="lg:hidden"
                    >
                      <Menu className="size-5" />
                    </Button>
                  </SheetTrigger>
                  <SheetContent side="left" className="w-68 max-w-[82vw] p-0">
                    <SheetHeader className="px-5 py-4 pr-14">
                      <SheetTitle>
                        <BrandLogo badge="Admin" />
                      </SheetTitle>
                    </SheetHeader>
                    <div className="flex-1 overflow-y-auto">
                      <SidebarNav
                        collapsed={false}
                        pathname={location.pathname}
                        onNavigate={() => setMobileOpen(false)}
                      />
                    </div>
                  </SheetContent>
                </Sheet>

                {match && (
                  <nav
                    aria-label="面包屑"
                    className="flex items-center gap-0.5 text-sm"
                  >
                    {match.group.items.length > 1 ? (
                      <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                          <button
                            type="button"
                            className="hidden items-center gap-1 rounded-lg px-2 py-1 text-muted-foreground transition-colors hover:bg-muted/80 hover:text-foreground sm:inline-flex"
                          >
                            <span>{match.group.label}</span>
                            <ChevronDown className="size-3.5 opacity-60" />
                          </button>
                        </DropdownMenuTrigger>
                        <DropdownMenuContent align="start" className="w-44">
                          <DropdownMenuLabel className="text-xs font-normal text-muted-foreground">
                            {match.group.label}
                          </DropdownMenuLabel>
                          {match.group.items.map((navItem) => {
                            const NavIcon = navItem.icon;
                            const isCurrent = navItem.path === match.item.path;
                            return (
                              <DropdownMenuItem key={navItem.path} asChild>
                                <Link
                                  to={navItem.path}
                                  className="flex items-center justify-between gap-2"
                                >
                                  <span className="flex items-center gap-2">
                                    <NavIcon className="size-4 text-muted-foreground" />
                                    <span>{navItem.label}</span>
                                  </span>
                                  {isCurrent && (
                                    <Check className="size-3.5 text-primary" />
                                  )}
                                </Link>
                              </DropdownMenuItem>
                            );
                          })}
                        </DropdownMenuContent>
                      </DropdownMenu>
                    ) : (
                      <Link
                        to={match.item.path}
                        className="hidden rounded-lg px-2 py-1 text-muted-foreground transition-colors hover:bg-muted/80 hover:text-foreground sm:inline-flex"
                      >
                        {match.group.label}
                      </Link>
                    )}

                    <ChevronRight className="hidden size-3.5 text-muted-foreground/55 sm:inline" />

                    {match.subLabel ? (
                      <>
                        <Link
                          to={match.item.path}
                          className="rounded-lg px-2 py-1 text-muted-foreground transition-colors hover:bg-muted/80 hover:text-foreground"
                        >
                          {match.item.label}
                        </Link>
                        <ChevronRight className="size-3.5 text-muted-foreground/55" />
                        <span className="px-1.5 font-medium text-foreground">
                          {match.subLabel}
                        </span>
                      </>
                    ) : (
                      <Link
                        to={match.item.path}
                        className="rounded-lg px-2 py-1 font-medium text-foreground transition-colors hover:bg-muted/70"
                      >
                        {match.item.label}
                      </Link>
                    )}
                  </nav>
                )}
              </div>

              <div className="flex items-center gap-1.5">
                <ThemeToggle className="rounded-full text-muted-foreground hover:text-foreground" />

                {account && (
                  <DropdownMenu>
                    <DropdownMenuTrigger asChild>
                      <Button
                        variant="ghost"
                        className="h-9 gap-2 rounded-full pr-3 pl-1.5 hover:bg-muted/70"
                      >
                        <Avatar className="size-6">
                          <AvatarImage
                            src={account.avatarUrl ?? undefined}
                            alt={account.nickname}
                          />
                          <AvatarFallback className="bg-primary/12 text-[11px] font-semibold text-primary">
                            {getAvatarFallback(account.nickname)}
                          </AvatarFallback>
                        </Avatar>
                        <span className="hidden max-w-28 truncate text-sm font-medium sm:inline">
                          {account.nickname}
                        </span>
                      </Button>
                    </DropdownMenuTrigger>
                    <DropdownMenuContent align="end" className="w-56">
                      <DropdownMenuLabel className="font-normal">
                        <div className="flex items-center gap-2.5">
                          <Avatar className="size-8 shrink-0">
                            <AvatarImage
                              src={account.avatarUrl ?? undefined}
                              alt={account.nickname}
                            />
                            <AvatarFallback className="bg-primary/12 text-xs font-semibold text-primary">
                              {getAvatarFallback(account.nickname)}
                            </AvatarFallback>
                          </Avatar>
                          <div className="min-w-0">
                            <p className="truncate text-sm font-medium leading-tight">
                              {account.nickname}
                            </p>
                            <p className="mt-0.5 truncate font-mono text-xs text-muted-foreground">
                              @{account.username}
                            </p>
                          </div>
                        </div>
                      </DropdownMenuLabel>
                      <DropdownMenuSeparator />
                      <DropdownMenuItem
                        onClick={() => setPasswordDialogOpen(true)}
                      >
                        <KeyRound className="size-4" />
                        修改密码
                      </DropdownMenuItem>
                      <DropdownMenuItem
                        variant="destructive"
                        disabled={logoutMutation.isPending}
                        onClick={() => logoutMutation.mutate()}
                      >
                        <LogOut className="size-4" />
                        退出登录
                      </DropdownMenuItem>
                    </DropdownMenuContent>
                  </DropdownMenu>
                )}
              </div>
            </header>

            <main className="flex-1 px-6 pt-6 pb-12 sm:px-8">
              <motion.div
                key={routeTransitionKey}
                initial={{ opacity: 0, y: 10 }}
                animate={{ opacity: 1, y: 0 }}
                transition={{ duration: 0.26, ease: [0.22, 1, 0.36, 1] }}
                className="mx-auto w-full max-w-7xl"
              >
                <Outlet />
              </motion.div>
            </main>
          </div>
        </div>

        <ChangePasswordDialog
          open={passwordDialogOpen}
          onOpenChange={setPasswordDialogOpen}
        />
      </div>
    </MotionConfig>
  );
}
