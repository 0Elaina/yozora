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
  ChevronRight,
  KeyRound,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
} from "lucide-react";
import { MotionConfig, motion } from "motion/react";
import { useState } from "react";
import { Link, NavLink, Outlet, useLocation } from "react-router";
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
  onNavigate,
}: {
  collapsed: boolean;
  onNavigate?: () => void;
}) {
  return (
    <nav
      aria-label="管理端导航"
      className="flex-1 space-y-5 overflow-y-auto px-3 py-3"
    >
      {ADMIN_NAV_GROUPS.map((group) => (
        <div key={group.id} className="space-y-0.5">
          {!collapsed ? (
            <div className="px-2.5 pb-1.5 text-[11px] font-medium text-muted-foreground/80">
              {group.label}
            </div>
          ) : (
            <div className="mx-auto my-2 h-px w-5 bg-border/60" />
          )}

          {group.items.map(({ path, label, icon: Icon, end }) => {
            const navLink = (
              <NavLink
                key={path}
                to={path}
                end={end}
                onClick={onNavigate}
                className={({ isActive }) =>
                  cn(
                    "relative flex items-center gap-2.5 rounded-xl px-2.5 py-2 text-sm font-medium transition-colors",
                    collapsed && "justify-center px-0",
                    isActive
                      ? "text-foreground"
                      : "text-muted-foreground hover:bg-foreground/5 hover:text-foreground",
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    {isActive && (
                      <motion.span
                        layoutId="admin-nav-active"
                        transition={{
                          type: "spring",
                          stiffness: 460,
                          damping: 36,
                        }}
                        className="absolute inset-0 rounded-xl bg-card shadow-xs ring-1 ring-border/75"
                      />
                    )}
                    <Icon
                      className={cn(
                        "relative size-4 shrink-0",
                        isActive && "text-primary",
                      )}
                    />
                    {!collapsed && (
                      <span className="relative truncate">{label}</span>
                    )}
                  </>
                )}
              </NavLink>
            );

            if (!collapsed) {
              return navLink;
            }

            return (
              <Tooltip key={path} delayDuration={120}>
                <TooltipTrigger asChild>{navLink}</TooltipTrigger>
                <TooltipContent side="right">{label}</TooltipContent>
              </Tooltip>
            );
          })}
        </div>
      ))}
    </nav>
  );
}

/** 一体化内嵌工作台布局（无硬框线分割，侧栏融入柔和底壳，主内容区圆角内嵌） */
export function AdminLayout() {
  const location = useLocation();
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
        {/* 左侧无缝融入底壳的侧栏 */}
        <aside
          className={cn(
            "hidden shrink-0 flex-col transition-[width] duration-200 lg:flex",
            collapsed ? "w-[68px]" : "w-58",
          )}
        >
          <div
            className={cn(
              "flex h-15 items-center px-5",
              collapsed && "justify-center px-0",
            )}
          >
            <Link to="/" className="transition-opacity hover:opacity-80">
              <BrandLogo badge="Admin" compact={collapsed} />
            </Link>
          </div>

          <SidebarNav collapsed={collapsed} />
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
                        onNavigate={() => setMobileOpen(false)}
                      />
                    </div>
                  </SheetContent>
                </Sheet>

                {match && (
                  <nav
                    aria-label="面包屑"
                    className="flex items-center gap-1.5 text-sm"
                  >
                    <span className="hidden text-muted-foreground sm:inline">
                      {match.group.label}
                    </span>
                    <ChevronRight className="hidden size-3.5 text-muted-foreground/60 sm:inline" />
                    <span className="font-medium text-foreground">
                      {match.item.label}
                    </span>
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
              <div className="mx-auto w-full max-w-7xl">
                <Outlet />
              </div>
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
