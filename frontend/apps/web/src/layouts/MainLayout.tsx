import { useMutation } from "@tanstack/react-query";
import { getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
import { BrandLogo, BrandMark } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@yozora/ui/components/dropdown-menu";
import { Input } from "@yozora/ui/components/input";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetTrigger,
} from "@yozora/ui/components/sheet";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { cn } from "@yozora/ui/lib/utils";
import {
  Bookmark,
  CalendarDays,
  Compass,
  Flame,
  History,
  Home,
  LogOut,
  Menu,
  Search,
  User,
} from "lucide-react";
import { motion } from "motion/react";
import { type FormEvent, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthApi,
  webAuthStore,
  webQueryClient,
} from "@/lib/client";

const NAV_ITEMS = [
  { to: "/", label: "首页", icon: Home, end: true },
  { to: "/animes", label: "番剧目录", icon: Compass, end: false },
  { to: "/calendar", label: "放送日历", icon: CalendarDays, end: false },
  { to: "/rankings", label: "排行榜", icon: Flame, end: false },
] as const;

export function MainLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const status = useWebAuth((state) => state.status);
  const account = useWebAuth((state) => state.account);
  const [keyword, setKeyword] = useState("");
  const [mobileOpen, setMobileOpen] = useState(false);

  const logoutMutation = useMutation({
    mutationFn: () => webAuthApi.logout(),
    onSettled() {
      webAuthStore.getState().clearSession(true);
      void webQueryClient.invalidateQueries();
      toast.success("已退出登录");
    },
  });

  const currentPath = `${location.pathname}${location.search}`;
  const loginHref =
    location.pathname === "/"
      ? "/login"
      : `/login?redirect=${encodeURIComponent(currentPath)}`;
  const registerHref =
    location.pathname === "/"
      ? "/register"
      : `/register?redirect=${encodeURIComponent(currentPath)}`;

  const handleSearch = (event: FormEvent) => {
    event.preventDefault();
    const trimmed = keyword.trim();
    navigate(
      trimmed ? `/animes?keyword=${encodeURIComponent(trimmed)}` : "/animes",
    );
    setMobileOpen(false);
  };

  return (
    <div className="yozora-starfield flex min-h-screen flex-col bg-background text-foreground">
      <header className="yozora-glass sticky top-0 z-40 border-b border-border/60">
        <div className="mx-auto flex h-16 max-w-7xl items-center justify-between gap-4 px-4 sm:px-6 lg:px-8">
          <div className="flex items-center gap-6">
            <Link to="/" className="transition-opacity hover:opacity-90">
              <BrandLogo subtitle="夜空番剧" />
            </Link>

            <nav
              aria-label="主导航"
              className="hidden items-center gap-1 md:flex"
            >
              {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
                <NavLink
                  key={to}
                  to={to}
                  end={end}
                  className={({ isActive }) =>
                    cn(
                      "relative flex items-center gap-1.5 rounded-full px-3.5 py-1.5 text-sm font-medium transition-colors",
                      isActive
                        ? "text-foreground"
                        : "text-muted-foreground hover:text-foreground",
                    )
                  }
                >
                  {({ isActive }) => (
                    <>
                      {isActive && (
                        <motion.span
                          layoutId="web-nav-pill"
                          transition={{
                            type: "spring",
                            stiffness: 420,
                            damping: 34,
                          }}
                          className="absolute inset-0 rounded-full border border-primary/25 bg-primary/12"
                        />
                      )}
                      <Icon className="relative size-3.5" />
                      <span className="relative">{label}</span>
                    </>
                  )}
                </NavLink>
              ))}
            </nav>
          </div>

          <div className="flex items-center gap-2 sm:gap-3">
            <form
              onSubmit={handleSearch}
              className="relative hidden w-56 lg:block xl:w-68"
            >
              <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={keyword}
                onChange={(event) => setKeyword(event.target.value)}
                placeholder="搜索番剧、原名或别名..."
                className="h-9 rounded-full border-border/70 bg-secondary/55 pl-9 text-sm backdrop-blur-sm focus-visible:bg-background"
              />
            </form>

            <ThemeToggle className="rounded-full" />

            {status === "hydrating" && (
              <Skeleton className="h-9 w-24 rounded-full" />
            )}

            {status === "unauthenticated" && (
              <div className="hidden items-center gap-2 sm:flex">
                <Button
                  variant="ghost"
                  size="sm"
                  asChild
                  className="rounded-full px-4"
                >
                  <Link to={loginHref}>登录</Link>
                </Button>
                <Button
                  size="sm"
                  asChild
                  className="rounded-full px-4 shadow-sm"
                >
                  <Link to={registerHref}>加入夜空</Link>
                </Button>
              </div>
            )}

            {status === "authenticated" && account && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button
                    variant="ghost"
                    className="h-9 gap-2 rounded-full border border-border/70 bg-card/70 pr-3 pl-1.5 hover:bg-accent"
                  >
                    <Avatar className="size-6">
                      <AvatarImage
                        src={account.avatarUrl ?? undefined}
                        alt={account.nickname}
                      />
                      <AvatarFallback className="bg-primary/15 text-[11px] font-semibold text-primary">
                        {getAvatarFallback(account.nickname)}
                      </AvatarFallback>
                    </Avatar>
                    <span className="hidden max-w-24 truncate text-sm font-medium sm:inline">
                      {account.nickname}
                    </span>
                  </Button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end" className="w-52">
                  <DropdownMenuLabel className="font-normal">
                    <div className="flex flex-col space-y-0.5">
                      <p className="truncate text-sm font-semibold">
                        {account.nickname}
                      </p>
                      <p className="truncate font-mono text-xs text-muted-foreground">
                        @{account.username}
                      </p>
                    </div>
                  </DropdownMenuLabel>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem asChild>
                    <Link to="/me" className="flex items-center gap-2">
                      <User className="size-4" />
                      个人中心
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuItem asChild>
                    <Link
                      to="/me?tab=favorites"
                      className="flex items-center gap-2"
                    >
                      <Bookmark className="size-4" />
                      我的追番收藏
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuItem asChild>
                    <Link
                      to="/me?tab=history"
                      className="flex items-center gap-2"
                    >
                      <History className="size-4" />
                      观看历史
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem
                    disabled={logoutMutation.isPending}
                    onClick={() => logoutMutation.mutate()}
                    className="text-destructive focus:text-destructive"
                  >
                    <LogOut className="size-4" />
                    退出登录
                  </DropdownMenuItem>
                </DropdownMenuContent>
              </DropdownMenu>
            )}

            <Sheet open={mobileOpen} onOpenChange={setMobileOpen}>
              <SheetTrigger asChild>
                <Button
                  variant="ghost"
                  size="icon"
                  aria-label="打开导航菜单"
                  className="rounded-full md:hidden"
                >
                  <Menu className="size-5" />
                </Button>
              </SheetTrigger>
              <SheetContent side="right" className="w-76">
                <SheetHeader>
                  <SheetTitle>
                    <BrandLogo subtitle="夜空番剧" />
                  </SheetTitle>
                </SheetHeader>
                <div className="mt-6 flex flex-col gap-5 px-4">
                  <form onSubmit={handleSearch} className="relative">
                    <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
                    <Input
                      value={keyword}
                      onChange={(event) => setKeyword(event.target.value)}
                      placeholder="搜索番剧..."
                      className="pl-9"
                    />
                  </form>
                  <nav className="flex flex-col gap-1">
                    {NAV_ITEMS.map(({ to, label, icon: Icon, end }) => (
                      <NavLink
                        key={to}
                        to={to}
                        end={end}
                        onClick={() => setMobileOpen(false)}
                        className={({ isActive }) =>
                          cn(
                            "flex items-center gap-2.5 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors",
                            isActive
                              ? "bg-primary/12 text-primary"
                              : "text-muted-foreground hover:bg-muted hover:text-foreground",
                          )
                        }
                      >
                        <Icon className="size-4" />
                        {label}
                      </NavLink>
                    ))}
                  </nav>
                  {status === "unauthenticated" && (
                    <div className="grid grid-cols-2 gap-2 pt-2">
                      <Button variant="outline" asChild>
                        <Link
                          to={loginHref}
                          onClick={() => setMobileOpen(false)}
                        >
                          登录
                        </Link>
                      </Button>
                      <Button asChild>
                        <Link
                          to={registerHref}
                          onClick={() => setMobileOpen(false)}
                        >
                          注册
                        </Link>
                      </Button>
                    </div>
                  )}
                </div>
              </SheetContent>
            </Sheet>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-8 sm:px-6 lg:px-8">
        <Outlet />
      </main>

      <footer className="border-t border-border/50 bg-background/50 py-6 backdrop-blur-sm">
        <div className="mx-auto flex max-w-7xl flex-col items-center justify-between gap-3 px-4 text-xs text-muted-foreground sm:flex-row sm:px-6 lg:px-8">
          <div className="flex items-center gap-2">
            <BrandMark className="size-5" />
            <span className="font-display font-semibold tracking-wider text-foreground">
              YOZORA
            </span>
            <span>· 二次元番剧点播与追番平台</span>
          </div>
          <p className="font-mono text-[11px] tracking-wide">
            HLS STREAMING · DANMAKU TIMELINE · ANIME ARCHIVE
          </p>
        </div>
      </footer>
    </div>
  );
}
