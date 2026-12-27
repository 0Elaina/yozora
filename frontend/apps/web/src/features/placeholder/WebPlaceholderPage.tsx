import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import {
  ArrowUpRight,
  CalendarDays,
  Compass,
  Flame,
  SearchX,
} from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";

const QUICK_LINKS = [
  { to: "/animes", icon: Compass, label: "番剧" },
  { to: "/calendar", icon: CalendarDays, label: "时间表" },
  { to: "/rankings", icon: Flame, label: "排行榜" },
] as const;

export function WebHomePlaceholder() {
  return (
    <div className="space-y-8">
      <motion.section
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
        className="py-10 sm:py-14"
      >
        <h1 className="font-display text-3xl font-semibold tracking-tight text-foreground sm:text-4xl">
          首页
        </h1>
        <p className="mt-2 text-sm text-muted-foreground">内容建设中</p>
      </motion.section>

      <section className="grid gap-4 sm:grid-cols-3">
        {QUICK_LINKS.map(({ to, icon: Icon, label }, index) => (
          <motion.div
            key={to}
            initial={{ opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{
              duration: 0.26,
              delay: 0.05 * (index + 1),
              ease: [0.22, 1, 0.36, 1],
            }}
          >
            <Link
              to={to}
              className="yozora-liquid-glass yozora-liquid-glass-interactive group flex items-center justify-between rounded-2xl px-6 py-5 hover:-translate-y-0.5"
            >
              <div className="flex items-center gap-3.5">
                <div className="flex size-10 items-center justify-center rounded-xl bg-primary/12 text-primary transition-colors duration-200 group-hover:bg-primary group-hover:text-primary-foreground">
                  <Icon className="size-4.5" />
                </div>
                <span className="font-display text-base font-medium text-foreground">
                  {label}
                </span>
              </div>
              <ArrowUpRight className="size-4 text-muted-foreground transition-all duration-200 group-hover:translate-x-0.5 group-hover:-translate-y-0.5 group-hover:text-primary" />
            </Link>
          </motion.div>
        ))}
      </section>
    </div>
  );
}

export interface WebModulePlaceholderProps {
  title: string;
}

export function WebModulePlaceholder({ title }: WebModulePlaceholderProps) {
  return (
    <StateView
      icon={<Compass className="size-5" />}
      title={title}
      description="内容建设中"
      action={
        <Button variant="outline" asChild className="rounded-full">
          <Link to="/">返回首页</Link>
        </Button>
      }
    />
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
