import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import {
  ArrowRight,
  CalendarDays,
  Compass,
  Flame,
  SearchX,
  User,
} from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";
import { useWebAuth } from "@/lib/client";

const QUICK_LINKS = [
  { to: "/animes", icon: Compass, label: "番剧" },
  { to: "/calendar", icon: CalendarDays, label: "时间表" },
  { to: "/rankings", icon: Flame, label: "排行榜" },
] as const;

export function WebHomePlaceholder() {
  return (
    <div className="space-y-6">
      <motion.section
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.3, ease: [0.22, 1, 0.36, 1] }}
        className="yozora-surface relative overflow-hidden rounded-3xl border border-border/80 p-8 sm:p-12"
      >
        <div className="pointer-events-none absolute inset-x-12 top-0 h-px bg-linear-to-r from-transparent via-primary/60 to-transparent" />
        <div className="pointer-events-none absolute -top-28 -right-12 size-80 rounded-full bg-primary/22 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-28 left-1/3 size-72 rounded-full bg-starlight/16 blur-3xl" />
        <svg
          aria-hidden="true"
          viewBox="0 0 360 360"
          className="pointer-events-none absolute -top-12 -right-12 size-72 opacity-25"
        >
          <circle
            cx="180"
            cy="180"
            r="140"
            fill="none"
            stroke="var(--primary)"
            strokeWidth="1"
            strokeDasharray="4 8"
          />
          <circle
            cx="180"
            cy="180"
            r="92"
            fill="none"
            stroke="var(--starlight)"
            strokeWidth="1"
          />
          <circle cx="272" cy="180" r="3" fill="var(--starlight)" />
        </svg>

        <div className="relative space-y-2">
          <h1 className="font-display text-3xl font-bold tracking-tight sm:text-4xl">
            <span className="bg-linear-to-r from-foreground via-foreground to-primary bg-clip-text text-transparent">
              首页
            </span>
          </h1>
          <p className="text-sm text-muted-foreground">内容建设中</p>
        </div>
      </motion.section>

      <section className="grid gap-4 sm:grid-cols-3">
        {QUICK_LINKS.map(({ to, icon: Icon, label }, index) => (
          <motion.div
            key={to}
            initial={{ opacity: 0, y: 12 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              duration: 0.28,
              delay: 0.06 * (index + 1),
              ease: [0.22, 1, 0.36, 1],
            }}
          >
            <Link
              to={to}
              className="yozora-surface group relative flex items-center justify-between overflow-hidden rounded-2xl border border-border/80 px-5 py-5 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/45 hover:shadow-lg hover:shadow-primary/10"
            >
              <div className="pointer-events-none absolute -top-10 -right-10 size-28 rounded-full bg-primary/0 blur-2xl transition-colors duration-300 group-hover:bg-primary/18" />
              <div className="relative flex items-center gap-3.5">
                <div className="flex size-10 items-center justify-center rounded-xl border border-primary/20 bg-primary/12 text-primary transition-colors duration-200 group-hover:bg-primary group-hover:text-primary-foreground">
                  <Icon className="size-4.5" />
                </div>
                <span className="font-display text-base font-semibold text-foreground">
                  {label}
                </span>
              </div>
              <ArrowRight className="relative size-4 text-muted-foreground transition-all duration-200 group-hover:translate-x-1 group-hover:text-primary" />
            </Link>
          </motion.div>
        ))}
      </section>
    </div>
  );
}

export interface WebModulePlaceholderProps {
  title: string;
  showAccountCard?: boolean;
}

export function WebModulePlaceholder({
  title,
  showAccountCard = false,
}: WebModulePlaceholderProps) {
  const account = useWebAuth((state) => state.account);

  return (
    <div className="space-y-4">
      <StateView
        icon={
          showAccountCard ? (
            <User className="size-5" />
          ) : (
            <Compass className="size-5" />
          )
        }
        title={title}
        description="内容建设中"
        action={
          <Button variant="outline" asChild className="rounded-full">
            <Link to="/">返回首页</Link>
          </Button>
        }
      />
      {showAccountCard && account && (
        <section className="yozora-surface rounded-2xl border border-border/80 p-6">
          <dl className="grid gap-4 text-sm sm:grid-cols-3">
            <div>
              <dt className="text-muted-foreground">昵称</dt>
              <dd className="mt-1 font-medium">{account.nickname}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">用户名</dt>
              <dd className="mt-1 font-mono">{account.username}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">账号 ID</dt>
              <dd className="mt-1 font-mono text-xs">{account.id}</dd>
            </div>
          </dl>
        </section>
      )}
    </div>
  );
}

export function WebNotFoundPage() {
  return (
    <StateView
      icon={<SearchX className="size-5" />}
      title="页面不存在"
      action={
        <Button asChild className="rounded-full">
          <Link to="/">返回首页</Link>
        </Button>
      }
    />
  );
}
