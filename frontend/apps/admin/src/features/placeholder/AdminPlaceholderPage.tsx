import { useQuery } from "@tanstack/react-query";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { ArrowUpRight, SearchX } from "lucide-react";
import { motion } from "motion/react";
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
    <div className="space-y-8">
      <motion.section
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
        className="flex flex-wrap items-end justify-between gap-4 pb-2"
      >
        <div>
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            概览
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">统计图表建设中</p>
        </div>
        {currentAccount && (
          <div className="flex items-center gap-2 rounded-full border border-border/70 bg-muted/45 px-3.5 py-1.5 text-sm">
            <span className="font-medium">{currentAccount.nickname}</span>
            <span className="font-mono text-xs text-muted-foreground">
              @{currentAccount.username}
            </span>
            <Badge variant="secondary" className="font-mono text-[11px]">
              {currentAccount.role}
            </Badge>
          </div>
        )}
      </motion.section>

      <div className="space-y-6">
        {ADMIN_NAV_GROUPS.filter((group) => group.id !== "overview").map(
          (group) => (
            <section key={group.id} className="space-y-3">
              <h2 className="text-xs font-medium text-muted-foreground">
                {group.label}
              </h2>
              <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
                {group.items.map(({ path, label, icon: Icon }) => (
                  <Link
                    key={path}
                    to={path}
                    className="yozora-surface group flex items-center justify-between rounded-xl px-4 py-3.5 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/35"
                  >
                    <div className="flex items-center gap-3">
                      <div className="flex size-8.5 items-center justify-center rounded-lg bg-primary/10 text-primary transition-colors duration-200 group-hover:bg-primary group-hover:text-primary-foreground">
                        <Icon className="size-4" />
                      </div>
                      <span className="text-sm font-medium text-foreground">
                        {label}
                      </span>
                    </div>
                    <ArrowUpRight className="size-4 text-muted-foreground/60 transition-transform duration-200 group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-primary" />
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
