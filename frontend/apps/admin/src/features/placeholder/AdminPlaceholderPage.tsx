import { useQuery } from "@tanstack/react-query";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { ArrowUpRight, SearchX, ShieldCheck } from "lucide-react";
import { useEffect } from "react";
import { Link } from "react-router";
import { ADMIN_NAV_GROUPS, type AdminNavItem } from "@/layouts/nav-config";
import { adminAuthApi, adminAuthStore, useAdminAuth } from "@/lib/client";

export function AdminDashboardPlaceholder() {
  const account = useAdminAuth((state) => state.account);

  const meQuery = useQuery({
    queryKey: ["admin", "auth", "me"],
    queryFn: () => adminAuthApi.getMe(),
  });

  useEffect(() => {
    if (meQuery.data) {
      adminAuthStore.getState().setAccount(meQuery.data);
    }
  }, [meQuery.data]);

  const currentAccount = meQuery.data ?? account;

  return (
    <div className="space-y-6">
      <section className="relative overflow-hidden rounded-2xl border border-border/80 bg-card/90 p-7 sm:p-8">
        <div className="pointer-events-none absolute -top-24 -right-12 size-64 rounded-full bg-primary/12 blur-3xl" />

        <div className="relative flex flex-col justify-between gap-6 md:flex-row md:items-center">
          <div className="space-y-2.5">
            <Badge
              variant="outline"
              className="border-primary/25 bg-primary/8 font-mono text-[11px] tracking-wider text-primary uppercase"
            >
              STUDIO DECK · READY
            </Badge>
            <h1 className="font-display text-2xl font-bold tracking-tight sm:text-3xl">
              欢迎回来，{currentAccount?.nickname ?? "管理员"}
            </h1>
            <p className="max-w-2xl text-sm leading-relaxed text-muted-foreground">
              管理端 Cookie
              会话隔离、严苛路由守卫、播控台主壳与管理员自助改密已就绪。后续业务分支将陆续接入实时统计看板与各领域治理模块。
            </p>
          </div>

          {currentAccount && (
            <div className="shrink-0 rounded-xl border border-border/80 bg-background/80 px-4 py-3 text-xs">
              <div className="flex items-center gap-2 font-medium text-foreground">
                <ShieldCheck className="size-4 text-primary" />
                <span>{currentAccount.username}</span>
                <Badge variant="secondary" className="font-mono text-[10px]">
                  {currentAccount.role}
                </Badge>
              </div>
              <p className="mt-1.5 font-mono text-[11px] text-muted-foreground">
                ID: {currentAccount.id}
              </p>
            </div>
          )}
        </div>
      </section>

      <div className="space-y-5">
        {ADMIN_NAV_GROUPS.filter((group) => group.id !== "overview").map(
          (group) => (
            <section key={group.id} className="space-y-3">
              <div className="flex items-center gap-2">
                <h2 className="text-sm font-semibold text-foreground">
                  {group.label}
                </h2>
                <span className="font-mono text-[10px] tracking-widest text-muted-foreground">
                  {group.code}
                </span>
              </div>

              <div className="grid gap-3.5 sm:grid-cols-2 xl:grid-cols-3">
                {group.items.map(({ path, label, icon: Icon, description }) => (
                  <Link
                    key={path}
                    to={path}
                    className="group flex flex-col justify-between rounded-xl border border-border/80 bg-card/85 p-5 transition-all hover:border-primary/40 hover:shadow-md hover:shadow-primary/5"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground">
                        <Icon className="size-4" />
                      </div>
                      <ArrowUpRight className="size-4 text-muted-foreground/60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-primary" />
                    </div>
                    <div className="mt-4 space-y-1">
                      <h3 className="text-sm font-semibold text-foreground">
                        {label}
                      </h3>
                      <p className="line-clamp-2 text-xs leading-relaxed text-muted-foreground">
                        {description}
                      </p>
                    </div>
                  </Link>
                ))}
              </div>
            </section>
          ),
        )}
      </div>
    </div>
  );
}

export function AdminModulePlaceholder({ item }: { item: AdminNavItem }) {
  const Icon = item.icon;
  return (
    <StateView
      icon={<Icon className="size-5" />}
      eyebrow={item.eyebrow}
      title={item.label}
      description={item.description}
      action={
        <Button variant="outline" asChild>
          <Link to="/">返回概览仪表盘</Link>
        </Button>
      }
    />
  );
}

export function AdminNotFoundPage() {
  return (
    <StateView
      icon={<SearchX className="size-5" />}
      eyebrow="404 · NOT FOUND"
      title="未找到对应的控制台页面"
      description="请检查访问路径或从左侧导航栏重新选择功能模块。"
      action={
        <Button asChild>
          <Link to="/">返回概览仪表盘</Link>
        </Button>
      }
    />
  );
}
