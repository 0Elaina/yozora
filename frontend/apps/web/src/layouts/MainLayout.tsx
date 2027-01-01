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
import { Skeleton } from "@yozora/ui/components/skeleton";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { cn } from "@yozora/ui/lib/utils";
import {
  ArrowRight,
  Bookmark,
  History,
  LogOut,
  Menu,
  Search,
  User,
  X,
} from "lucide-react";
import { motion } from "motion/react";
import { type FormEvent, useEffect, useRef, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthApi,
  webAuthStore,
  webQueryClient,
} from "@/lib/client";

const NAV_ITEMS = [
  { to: "/", label: "首页", end: true },
  { to: "/animes", label: "番剧", end: false },
  { to: "/calendar", label: "时间表", end: false },
  { to: "/rankings", label: "排行榜", end: false },
] as const;

export function MainLayout() {
  const location = useLocation();
  const navigate = useNavigate();
  const status = useWebAuth((state) => state.status);
  const account = useWebAuth((state) => state.account);
  const [keyword, setKeyword] = useState("");
  const [mobileOpen, setMobileOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);
  const searchInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 12);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "/" || event.metaKey || event.ctrlKey || event.altKey) {
        return;
      }
      const tag = (event.target as HTMLElement | null)?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA") return;
      event.preventDefault();
      searchInputRef.current?.focus();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  const logoutMutation = useMutation({
    meta: { silentError: true },
    mutationFn: () => webAuthApi.logout(),
    onSuccess() {
      webAuthStore.getState().clearSession(true);
      void webQueryClient.invalidateQueries();
      toast.success("已退出登录");
    },
    onError() {
      toast.error("退出失败，当前会话可能仍有效，请重试");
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
    <div className="yozora-canvas flex min-h-screen flex-col text-foreground">
      {/* 无硬分割线的一体化顶栏：初始透明融入天光画布，滚动后平滑浮现亚克力层 */}
      <header
        className={cn(
          "sticky top-0 z-40 transition-all duration-300",
          scrolled ? "yozora-acrylic-bar py-3" : "bg-transparent py-5",
        )}
      >
        <div className="mx-auto flex max-w-7xl items-center justify-between gap-6 px-5 sm:px-8 lg:gap-10">
          {/* 左区：品牌 + 不换行纯文字导航 */}
          <div className="flex shrink-0 items-center gap-7">
            <Link
              to="/"
              className="shrink-0 transition-opacity hover:opacity-80"
            >
              <BrandLogo />
            </Link>

            <nav
              aria-label="主导航"
              className="hidden items-center gap-6 md:flex"
            >
              {NAV_ITEMS.map(({ to, label, end }) => (
                <NavLink
                  key={to}
                  to={to}
                  end={end}
                  className={({ isActive }) =>
                    cn(
                      "relative shrink-0 whitespace-nowrap py-1 text-[14px] font-medium transition-colors",
                      isActive
                        ? "text-foreground"
                        : "text-muted-foreground hover:text-foreground",
                    )
                  }
                >
                  {({ isActive }) => (
                    <>
                      <span>{label}</span>
                      {isActive && (
                        <motion.span
                          layoutId="web-nav-indicator"
                          transition={{
                            type: "spring",
                            stiffness: 460,
                            damping: 34,
                          }}
                          className="absolute right-0 -bottom-0.5 left-0 h-[2px] rounded-full bg-linear-to-r from-primary to-starlight"
                        />
                      )}
                    </>
                  )}
                </NavLink>
              ))}
            </nav>
          </div>

          {/* 中区：与顶栏等高协调的液态玻璃搜索胶囊 */}
          <form
            onSubmit={handleSearch}
            className="mx-auto hidden max-w-lg flex-1 md:flex"
          >
            <div className="yozora-liquid-glass yozora-liquid-glass-interactive group relative flex h-10 w-full items-center rounded-full px-4">
              <Search className="mr-2.5 size-4 shrink-0 text-muted-foreground transition-colors group-focus-within:text-primary" />
              <input
                ref={searchInputRef}
                type="search"
                value={keyword}
                onChange={(event) => setKeyword(event.target.value)}
                placeholder="搜索番剧"
                aria-label="搜索番剧"
                className="h-full w-full bg-transparent text-sm text-foreground placeholder:text-muted-foreground/75 focus:outline-none [&::-webkit-search-cancel-button]:hidden"
              />
              {keyword ? (
                <div className="ml-2 flex shrink-0 items-center gap-1">
                  <button
                    type="button"
                    aria-label="清空搜索"
                    onClick={() => {
                      setKeyword("");
                      searchInputRef.current?.focus();
                    }}
                    className="flex size-6 items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
                  >
                    <X className="size-3.5" />
                  </button>
                  <button
                    type="submit"
                    aria-label="提交搜索"
                    className="flex size-7 items-center justify-center rounded-full bg-primary text-primary-foreground transition-transform hover:scale-105"
                  >
                    <ArrowRight className="size-3.5" />
                  </button>
                </div>
              ) : (
                <kbd className="pointer-events-none ml-2.5 hidden h-5 min-w-5 shrink-0 items-center justify-center rounded border border-foreground/12 bg-foreground/5 px-1.5 font-mono text-[11px] text-muted-foreground/75 sm:inline-flex">
                  /
                </kbd>
              )}
            </div>
          </form>

          {/* 右区：主题切换 + 账号入口 */}
          <div className="flex shrink-0 items-center gap-2 whitespace-nowrap">
            <ThemeToggle className="rounded-full text-foreground/75 hover:text-foreground" />

            {status === "hydrating" && (
              <Skeleton className="h-9 w-22 rounded-full" />
            )}

            {status === "unauthenticated" && (
              <div className="hidden items-center gap-2 sm:flex">
                <Button
                  variant="ghost"
                  asChild
                  className="h-9 rounded-full px-4 text-foreground/80 hover:text-foreground"
                >
                  <Link to={loginHref}>登录</Link>
                </Button>
                <Button asChild className="h-9 rounded-full px-4.5">
                  <Link to={registerHref}>注册</Link>
                </Button>
              </div>
            )}

            {status === "authenticated" && account && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <Button
                    variant="ghost"
                    className="yozora-liquid-glass yozora-liquid-glass-interactive h-9 gap-2 rounded-full pr-3.5 pl-1.5 hover:bg-transparent"
                  >
                    <Avatar className="size-6.5">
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
                <DropdownMenuContent align="end" className="w-56">
                  <DropdownMenuLabel className="font-normal">
                    <div className="flex items-center gap-2.5">
                      <Avatar className="size-8 shrink-0">
                        <AvatarImage
                          src={account.avatarUrl ?? undefined}
                          alt={account.nickname}
                        />
                        <AvatarFallback className="bg-primary/15 text-xs font-semibold text-primary">
                          {getAvatarFallback(account.nickname)}
                        </AvatarFallback>
                      </Avatar>
                      <div className="min-w-0">
                        <p className="truncate text-sm font-medium leading-tight">
                          {account.nickname}
                        </p>
                        <p className="mt-0.5 truncate font-mono text-xs text-muted-foreground">
                          {account.email ?? `@${account.username}`}
                        </p>
                      </div>
                    </div>
                  </DropdownMenuLabel>
                  <DropdownMenuSeparator />
                  <DropdownMenuItem asChild>
                    <Link to="/me/profile">
                      <User className="size-4" />
                      个人中心
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuItem asChild>
                    <Link to="/me/favorites">
                      <Bookmark className="size-4" />
                      收藏
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuItem asChild>
                    <Link to="/me/history">
                      <History className="size-4" />
                      观看历史
                    </Link>
                  </DropdownMenuItem>
                  <DropdownMenuSeparator />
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
                    <BrandLogo />
                  </SheetTitle>
                </SheetHeader>
                <div className="flex flex-1 flex-col gap-5 overflow-y-auto px-5 py-5">
                  <form
                    onSubmit={handleSearch}
                    className="yozora-liquid-glass flex h-11 items-center rounded-full px-4"
                  >
                    <Search className="mr-2.5 size-4 text-muted-foreground" />
                    <input
                      type="search"
                      value={keyword}
                      onChange={(event) => setKeyword(event.target.value)}
                      placeholder="搜索番剧"
                      className="h-full w-full bg-transparent text-sm focus:outline-none"
                    />
                  </form>
                  <nav className="flex flex-col gap-1">
                    {NAV_ITEMS.map(({ to, label, end }) => (
                      <NavLink
                        key={to}
                        to={to}
                        end={end}
                        onClick={() => setMobileOpen(false)}
                        className={({ isActive }) =>
                          cn(
                            "rounded-lg px-3 py-2.5 text-sm font-medium transition-colors",
                            isActive
                              ? "bg-primary/12 text-primary"
                              : "text-muted-foreground hover:bg-muted hover:text-foreground",
                          )
                        }
                      >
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

      <main className="mx-auto w-full max-w-7xl flex-1 px-5 pt-6 pb-16 sm:px-8">
        <Outlet />
      </main>

      <footer className="py-6">
        <div className="mx-auto max-w-7xl px-5 text-xs text-muted-foreground/75 sm:px-8">
          © Yozora
        </div>
      </footer>
    </div>
  );
}
