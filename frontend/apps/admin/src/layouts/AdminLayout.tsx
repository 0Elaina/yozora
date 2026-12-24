import { useMutation } from "@tanstack/react-query";
import { getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { Badge } from "@yozora/ui/components/badge";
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
  ShieldCheck,
} from "lucide-react";
import { motion } from "motion/react";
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
      className="flex-1 space-y-5 overflow-y-auto px-3 py-4"
    >
      {ADMIN_NAV_GROUPS.map((group) => (
        <div key={group.id} className="space-y-1">
          {!collapsed ? (
            <div className="flex items-center justify-between px-2.5 pb-1">
              <span className="text-[11px] font-semibold tracking-wider text-muted-foreground">
                {group.label}
              </span>
              <span className="font-mono text-[9px] tracking-widest text-muted-foreground/60">
                {group.code}
              </span>
            </div>
          ) : (
            <div className="mx-auto my-2 h-px w-6 bg-border/80" />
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
                    "group relative flex items-center gap-2.5 rounded-lg px-2.5 py-2 text-sm font-medium transition-colors",
                    collapsed && "justify-center px-0",
                    isActive
                      ? "bg-primary/10 text-primary"
                      : "text-muted-foreground hover:bg-muted/80 hover:text-foreground",
                  )
                }
              >
                {({ isActive }) => (
                  <>
                    {isActive && (
                      <motion.span
                        layoutId="admin-nav-rail"
                        transition={{
                          type: "spring",
                          stiffness: 450,
                          damping: 36,
                        }}
                        className="absolute top-1.5 bottom-1.5 left-0 w-0.5 rounded-full bg-primary"
                      />
                    )}
                    <Icon className="size-4 shrink-0" />
                    {!collapsed && <span className="truncate">{label}</span>}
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

export function AdminLayout() {
  const location = useLocation();
  const account = useAdminAuth((state) => state.account);
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [passwordDialogOpen, setPasswordDialogOpen] = useState(false);

  const match = findAdminNavMatch(location.pathname);

  const logoutMutation = useMutation({
    mutationFn: () => adminAuthApi.logout(),
    onSettled() {
      adminAuthStore.getState().clearSession(true);
      adminQueryClient.clear();
      toast.success("已退出管理端");
    },
  });

  return (
    <div className="flex min-h-screen bg-background text-foreground">
      {/* 桌面端可折叠播控侧栏 */}
      <aside
        className={cn(
          "hidden shrink-0 flex-col border-r border-border/80 bg-card/75 transition-[width] duration-200 lg:flex",
          collapsed ? "w-[72px]" : "w-64",
        )}
      >
        <div
          className={cn(
            "flex h-15 items-center border-b border-border/75 px-4",
            collapsed && "justify-center px-0",
          )}
        >
          <Link to="/" className="transition-opacity hover:opacity-90">
            <BrandLogo
              badge="ADMIN"
              subtitle="番剧治理控制台"
              compact={collapsed}
            />
          </Link>
        </div>

        <SidebarNav collapsed={collapsed} />

        {!collapsed && (
          <div className="border-t border-border/75 px-4 py-3">
            <div className="flex items-center justify-between rounded-lg bg-muted/60 px-2.5 py-2">
              <div className="flex items-center gap-2 text-xs text-muted-foreground">
                <span className="size-2 rounded-full bg-emerald-500" />
                <span className="font-mono text-[11px]">STUDIO DECK</span>
              </div>
              <span className="font-mono text-[10px] text-muted-foreground">
                v1
              </span>
            </div>
          </div>
        )}
      </aside>

      {/* 主操作区 */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex h-15 items-center justify-between gap-4 border-b border-border/75 bg-background/85 px-4 backdrop-blur-md sm:px-6">
          <div className="flex items-center gap-2.5">
            <Button
              variant="ghost"
              size="icon"
              aria-label={collapsed ? "展开侧边栏" : "收起侧边栏"}
              onClick={() => setCollapsed((prev) => !prev)}
              className="hidden lg:inline-flex"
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
                  aria-label="打开管理端菜单"
                  className="lg:hidden"
                >
                  <Menu className="size-5" />
                </Button>
              </SheetTrigger>
              <SheetContent side="left" className="flex w-72 flex-col p-0">
                <SheetHeader className="border-b border-border/75 px-4 py-3.5 text-left">
                  <SheetTitle>
                    <BrandLogo badge="ADMIN" subtitle="番剧治理控制台" />
                  </SheetTitle>
                </SheetHeader>
                <SidebarNav
                  collapsed={false}
                  onNavigate={() => setMobileOpen(false)}
                />
              </SheetContent>
            </Sheet>

            <nav
              aria-label="面包屑"
              className="flex items-center gap-1.5 text-sm"
            >
              <span className="hidden font-mono text-xs tracking-wider text-muted-foreground sm:inline">
                YOZORA
              </span>
              {match && (
                <>
                  <ChevronRight className="hidden size-3.5 text-muted-foreground/70 sm:inline" />
                  <span className="hidden text-muted-foreground sm:inline">
                    {match.group.label}
                  </span>
                  <ChevronRight className="hidden size-3.5 text-muted-foreground/70 sm:inline" />
                  <span className="font-semibold text-foreground">
                    {match.item.label}
                  </span>
                </>
              )}
            </nav>
          </div>

          <div className="flex items-center gap-2">
            <ThemeToggle />

            {account && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button
                    variant="ghost"
                    className="h-9 gap-2.5 rounded-lg border border-border/75 bg-card/70 px-2.5 hover:bg-accent"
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
                    <div className="hidden flex-col items-start leading-tight sm:flex">
                      <span className="max-w-28 truncate text-xs font-semibold">
                        {account.nickname}
                      </span>
                      <span className="font-mono text-[10px] text-muted-foreground">
                        {account.role}
                      </span>
                    </div>
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" className="w-56">
                  <DropdownMenuLabel className="font-normal">
                    <div className="flex items-center justify-between gap-2">
                      <div className="min-w-0">
                        <p className="truncate text-sm font-semibold">
                          {account.nickname}
                        </p>
                        <p className="truncate font-mono text-xs text-muted-foreground">
                          @{account.username}
                        </p>
                      </div>
                      <Badge
                        variant="secondary"
                        className="shrink-0 gap-1 font-mono text-[10px]"
                      >
                        <ShieldCheck className="size-3 text-primary" />
                        {account.role}
                      </Badge>
                    </div>
                  </DropdownMenuLabel>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem onClick={() => setPasswordDialogOpen(true)}>
                    <KeyRound className="size-4" />
                    修改登录密码
                  </DropdownMenuItem>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem
                    disabled={logoutMutation.isPending}
                    onClick={() => logoutMutation.mutate()}
                    className="text-destructive focus:text-destructive"
                  >
                    <LogOut className="size-4" />
                    退出管理端
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
            )}
          </div>
        </header>

        <main className="yozora-grid-bg flex-1 p-5 sm:p-7">
          <div className="mx-auto w-full max-w-7xl">
            <Outlet />
          </div>
        </main>
      </div>

      <ChangePasswordDialog
        open={passwordDialogOpen}
        onOpenChange={setPasswordDialogOpen}
      />
    </div>
  );
}
