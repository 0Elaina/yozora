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
    <div className="space-y-6">
      <motion.section
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.25, ease: "easeOut" }}
        className="yozora-surface relative flex flex-wrap items-center justify-between gap-4 overflow-hidden rounded-2xl border border-border/80 p-6 sm:p-7"
      >
        <div className="pointer-events-none absolute inset-x-10 top-0 h-px bg-linear-to-r from-transparent via-primary/50 to-transparent" />
        <div className="pointer-events-none absolute -top-20 -right-10 size-56 rounded-full bg-primary/12 blur-3xl" />

        <div className="relative">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            概览
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">统计图表建设中</p>
        </div>
        {currentAccount && (
          <div className="relative flex items-center gap-2 rounded-xl border border-border/75 bg-background/70 px-3.5 py-2 text-sm backdrop-blur-sm">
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

      <div className="space-y-5">
        {ADMIN_NAV_GROUPS.filter((group) => group.id !== "overview").map(
          (group) => (
            <section key={group.id} className="space-y-2.5">
              <h2 className="text-xs font-medium text-muted-foreground">
                {group.label}
              </h2>
              <div className="grid gap-3.5 sm:grid-cols-2 lg:grid-cols-3">
                {group.items.map(({ path, label, icon: Icon }) => (
                  <Link
                    key={path}
                    to={path}
                    className="yozora-surface group relative flex items-center justify-between overflow-hidden rounded-xl border border-border/80 px-4 py-4 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/45 hover:shadow-md hover:shadow-primary/8"
                  >
                    <div className="flex items-center gap-3">
                      <div className="flex size-9 items-center justify-center rounded-lg border border-primary/20 bg-primary/10 text-primary transition-colors duration-200 group-hover:bg-primary group-hover:text-primary-foreground">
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
