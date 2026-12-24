import { useQuery } from "@tanstack/react-query";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { ArrowUpRight, SearchX } from "lucide-react";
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
      <section className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-border/80 bg-card p-6">
        <div>
          <h1 className="font-display text-xl font-semibold tracking-tight">
            概览
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">统计图表建设中</p>
        </div>
        {currentAccount && (
          <div className="flex items-center gap-2 text-sm">
            <span className="font-medium">{currentAccount.nickname}</span>
            <span className="font-mono text-xs text-muted-foreground">
              @{currentAccount.username}
            </span>
            <Badge variant="secondary" className="font-mono text-[11px]">
              {currentAccount.role}
            </Badge>
          </div>
        )}
      </section>

      <div className="space-y-5">
        {ADMIN_NAV_GROUPS.filter((group) => group.id !== "overview").map(
          (group) => (
            <section key={group.id} className="space-y-2.5">
              <h2 className="text-xs font-medium text-muted-foreground">
                {group.label}
              </h2>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {group.items.map(({ path, label, icon: Icon }) => (
                  <Link
                    key={path}
                    to={path}
                    className="group flex items-center justify-between rounded-xl border border-border/80 bg-card px-4 py-3.5 transition-colors hover:border-primary/40"
                  >
                    <div className="flex items-center gap-3">
                      <div className="flex size-8 items-center justify-center rounded-lg bg-primary/10 text-primary">
                        <Icon className="size-4" />
                      </div>
                      <span className="text-sm font-medium text-foreground">
                        {label}
                      </span>
                    </div>
                    <ArrowUpRight className="size-4 text-muted-foreground/60 transition-transform group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-primary" />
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
      title={item.label}
      description="功能建设中"
      action={
        <Button variant="outline" asChild>
          <Link to="/">返回概览</Link>
        </Button>
      }
    />
  );
}

export function AdminNotFoundPage() {
  return (
    <StateView
      icon={<SearchX className="size-5" />}
      title="页面不存在"
      action={
        <Button asChild>
          <Link to="/">返回概览</Link>
        </Button>
      }
    />
  );
}
