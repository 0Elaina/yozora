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
      <section className="rounded-2xl border border-border/80 bg-card/85 p-8">
        <h1 className="font-display text-2xl font-semibold tracking-tight">
          首页
        </h1>
        <p className="mt-1.5 text-sm text-muted-foreground">内容建设中</p>
      </section>

      <section className="grid gap-3 sm:grid-cols-3">
        {QUICK_LINKS.map(({ to, icon: Icon, label }) => (
          <Link
            key={to}
            to={to}
            className="group flex items-center justify-between rounded-xl border border-border/80 bg-card/80 px-5 py-4 transition-colors hover:border-primary/40 hover:bg-card"
          >
            <div className="flex items-center gap-3">
              <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <Icon className="size-4" />
              </div>
              <span className="font-medium text-foreground">{label}</span>
            </div>
            <ArrowRight className="size-4 text-muted-foreground transition-transform group-hover:translate-x-0.5 group-hover:text-primary" />
          </Link>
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
        <section className="rounded-xl border border-border/80 bg-card/80 p-6">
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
