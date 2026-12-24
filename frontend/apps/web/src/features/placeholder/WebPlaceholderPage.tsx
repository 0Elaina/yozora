import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import {
  ArrowRight,
  CalendarDays,
  Compass,
  Flame,
  SearchX,
  Sparkles,
  UserCheck,
} from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";
import { useWebAuth } from "@/lib/client";

const QUICK_MODULES = [
  {
    to: "/animes",
    icon: Compass,
    eyebrow: "CATALOG & SEARCH",
    title: "番剧目录与全文检索",
    desc: "按分类、标签、年份、季度与连载状态精准筛选，支持 IK 实时联想。",
  },
  {
    to: "/calendar",
    icon: CalendarDays,
    eyebrow: "AIRING SCHEDULE",
    title: "当季新番放送日历",
    desc: "按星期纵览正在连载的新番排期，不错过每一话更新。",
  },
  {
    to: "/rankings",
    icon: Flame,
    eyebrow: "RANKINGS",
    title: "五维口碑与热度榜单",
    desc: "综合热度、连载新番、高分口碑、热门收藏与热议弹幕排行。",
  },
] as const;

export function WebHomePlaceholder() {
  const status = useWebAuth((state) => state.status);
  const account = useWebAuth((state) => state.account);

  return (
    <div className="space-y-8">
      <motion.section
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.3 }}
        className="relative overflow-hidden rounded-3xl border border-border/80 bg-card/80 p-8 sm:p-12"
      >
        <div className="pointer-events-none absolute -top-28 right-0 size-80 rounded-full bg-primary/18 blur-3xl" />
        <div className="pointer-events-none absolute -bottom-24 left-1/3 size-64 rounded-full bg-starlight/14 blur-3xl" />

        <div className="relative max-w-2xl space-y-5">
          <div className="flex flex-wrap items-center gap-2.5">
            <Badge
              variant="outline"
              className="border-primary/30 bg-primary/10 font-mono text-[11px] tracking-widest text-primary uppercase"
            >
              YOZORA STAGE · BASELINE READY
            </Badge>
            {status === "authenticated" && account && (
              <Badge variant="secondary" className="gap-1.5 font-normal">
                <UserCheck className="size-3.5 text-primary" />
                当前已登录：{account.nickname}
              </Badge>
            )}
          </div>

          <h1 className="font-display text-3xl leading-tight font-bold tracking-tight sm:text-5xl">
            夜空番剧放映厅，
            <span className="bg-linear-to-r from-primary via-starlight to-aurora bg-clip-text text-transparent">
              静候开场
            </span>
          </h1>

          <p className="text-sm leading-relaxed text-muted-foreground sm:text-base">
            用户端认证底座、Cookie
            无感续期与夜空主题主布局壳已就绪。后续业务分支将按顺序接入首页精选轮播、番剧目录搜索、HLS
            弹幕播放页与个人中心。
          </p>

          <div className="flex flex-wrap items-center gap-3 pt-2">
            {status === "authenticated" ? (
              <Button asChild className="gap-2 rounded-full px-6">
                <Link to="/me">
                  前往个人中心（守卫验证）
                  <ArrowRight className="size-4" />
                </Link>
              </Button>
            ) : (
              <>
                <Button asChild className="gap-2 rounded-full px-6">
                  <Link to="/login">
                    登录账号
                    <ArrowRight className="size-4" />
                  </Link>
                </Button>
                <Button variant="outline" asChild className="rounded-full px-6">
                  <Link to="/register">注册新账号</Link>
                </Button>
              </>
            )}
          </div>
        </div>
      </motion.section>

      <section className="grid gap-4 md:grid-cols-3">
        {QUICK_MODULES.map(({ to, icon: Icon, eyebrow, title, desc }) => (
          <Link
            key={to}
            to={to}
            className="group relative overflow-hidden rounded-2xl border border-border/75 bg-card/75 p-6 transition-all hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-lg hover:shadow-primary/5"
          >
            <div className="mb-4 flex items-center justify-between">
              <div className="flex size-10 items-center justify-center rounded-xl bg-primary/12 text-primary transition-colors group-hover:bg-primary group-hover:text-primary-foreground">
                <Icon className="size-5" />
              </div>
              <span className="font-mono text-[10px] tracking-widest text-muted-foreground uppercase">
                {eyebrow}
              </span>
            </div>
            <h2 className="font-display text-lg font-semibold text-foreground">
              {title}
            </h2>
            <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">
              {desc}
            </p>
          </Link>
        ))}
      </section>
    </div>
  );
}

export interface WebModulePlaceholderProps {
  eyebrow: string;
  title: string;
  description: string;
  showAccountCard?: boolean;
}

export function WebModulePlaceholder({
  eyebrow,
  title,
  description,
  showAccountCard = false,
}: WebModulePlaceholderProps) {
  const account = useWebAuth((state) => state.account);

  return (
    <div className="space-y-6">
      <StateView
        icon={<Sparkles className="size-5" />}
        eyebrow={eyebrow}
        title={title}
        description={description}
        action={
          <Button variant="outline" asChild className="rounded-full">
            <Link to="/">返回首页</Link>
          </Button>
        }
      />
      {showAccountCard && account && (
        <section className="rounded-2xl border border-border/80 bg-card/75 p-6">
          <p className="font-mono text-xs tracking-wider text-primary uppercase">
            AUTHENTICATED SESSION PREVIEW
          </p>
          <dl className="mt-4 grid gap-4 text-sm sm:grid-cols-3">
            <div>
              <dt className="text-muted-foreground">展示昵称</dt>
              <dd className="mt-1 font-medium">{account.nickname}</dd>
            </div>
            <div>
              <dt className="text-muted-foreground">登录用户名</dt>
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
      eyebrow="404 · NOT FOUND"
      title="这片夜空暂时没有内容"
      description="你访问的页面地址不存在或已被移除，可以返回首页继续探索番剧。"
      action={
        <Button asChild className="rounded-full">
          <Link to="/">返回首页</Link>
        </Button>
      }
    />
  );
}
