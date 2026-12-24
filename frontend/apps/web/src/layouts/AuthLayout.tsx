import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { ArrowLeft, Compass, Film, MessageSquareText } from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { Link } from "react-router";

const HIGHLIGHTS = [
  {
    icon: Film,
    title: "多清晰度 HLS 点播",
    desc: "流畅切片拉流与断点续播，无缝接续每一话精彩剧情",
  },
  {
    icon: MessageSquareText,
    title: "时间轴弹幕与评分短评",
    desc: "与同好共享此刻吐槽，沉淀值得回味的口碑评价",
  },
  {
    icon: Compass,
    title: "新番放送日历与多维榜单",
    desc: "按星期追更当季新作，精准发现高分宝藏番剧",
  },
] as const;

export interface AuthLayoutProps {
  title: string;
  subtitle: string;
  children: ReactNode;
}

export function AuthLayout({ title, subtitle, children }: AuthLayoutProps) {
  return (
    <div className="yozora-starfield relative flex min-h-screen bg-background text-foreground">
      {/* 左侧夜空放映厅叙事展板 */}
      <aside className="relative hidden w-[50%] flex-col justify-between overflow-hidden border-r border-border/60 bg-card/45 p-12 lg:flex xl:p-16">
        {/* 星轨装饰几何 */}
        <svg
          aria-hidden="true"
          viewBox="0 0 600 600"
          className="pointer-events-none absolute -top-20 -right-24 size-[540px] opacity-35"
        >
          <circle
            cx="300"
            cy="300"
            r="220"
            fill="none"
            stroke="var(--primary)"
            strokeWidth="1"
            strokeDasharray="4 8"
          />
          <circle
            cx="300"
            cy="300"
            r="145"
            fill="none"
            stroke="var(--starlight)"
            strokeWidth="1"
            strokeOpacity="0.6"
          />
          <circle cx="445" cy="300" r="4" fill="var(--starlight)" />
          <circle cx="190" cy="110" r="3" fill="var(--aurora)" />
          <circle cx="485" cy="180" r="2.5" fill="var(--primary)" />
        </svg>

        <div className="relative flex items-center justify-between">
          <Link to="/" className="transition-opacity hover:opacity-90">
            <BrandLogo subtitle="夜空番剧" />
          </Link>
          <Button
            variant="ghost"
            size="sm"
            asChild
            className="gap-1.5 rounded-full text-muted-foreground hover:text-foreground"
          >
            <Link to="/">
              <ArrowLeft className="size-3.5" />
              返回首页
            </Link>
          </Button>
        </div>

        <div className="relative my-auto max-w-lg space-y-8 py-12">
          <div className="space-y-4">
            <p className="font-mono text-xs font-medium tracking-[0.24em] text-primary uppercase">
              NOCTURNAL ANIME CINEMA
            </p>
            <h2 className="font-display text-4xl leading-[1.18] font-bold tracking-tight text-foreground xl:text-5xl">
              在夜空之下，
              <br />
              <span className="bg-linear-to-r from-primary via-starlight to-aurora bg-clip-text text-transparent">
                追寻每一帧星光
              </span>
            </h2>
            <p className="text-sm leading-relaxed text-muted-foreground">
              登录你的 Yozora
              账号，同步追番收藏、分集播放断点、评分短评与时间轴弹幕。
            </p>
          </div>

          <div className="space-y-3.5">
            {HIGHLIGHTS.map(({ icon: Icon, title: itemTitle, desc }) => (
              <div
                key={itemTitle}
                className="flex items-start gap-3.5 rounded-xl border border-border/60 bg-background/55 p-3.5 backdrop-blur-sm"
              >
                <div className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/12 text-primary">
                  <Icon className="size-4" />
                </div>
                <div className="space-y-0.5">
                  <p className="text-sm font-semibold text-foreground">
                    {itemTitle}
                  </p>
                  <p className="text-xs leading-relaxed text-muted-foreground">
                    {desc}
                  </p>
                </div>
              </div>
            ))}
          </div>
        </div>

        <p className="relative font-mono text-[11px] tracking-wider text-muted-foreground">
          YOZORA STREAMING PLATFORM · SECURE COOKIE SESSION
        </p>
      </aside>

      {/* 右侧认证表单舞台 */}
      <div className="relative flex flex-1 flex-col justify-between p-6 sm:p-10">
        <div className="flex items-center justify-between">
          <div className="lg:hidden">
            <Link to="/">
              <BrandLogo subtitle="夜空番剧" />
            </Link>
          </div>
          <div className="ml-auto flex items-center gap-2">
            <Button
              variant="ghost"
              size="sm"
              asChild
              className="gap-1.5 rounded-full text-muted-foreground lg:hidden"
            >
              <Link to="/">
                <ArrowLeft className="size-3.5" />
                首页
              </Link>
            </Button>
            <ThemeToggle className="rounded-full" />
          </div>
        </div>

        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.28, ease: "easeOut" }}
          className="mx-auto my-auto w-full max-w-md py-8"
        >
          <div className="rounded-2xl border border-border/80 bg-card/85 p-7 shadow-xl shadow-primary/5 backdrop-blur-md sm:p-8">
            <div className="mb-6 space-y-1.5">
              <h1 className="font-display text-2xl font-bold tracking-tight text-foreground">
                {title}
              </h1>
              <p className="text-sm text-muted-foreground">{subtitle}</p>
            </div>
            {children}
          </div>
        </motion.div>

        <div className="h-4" />
      </div>
    </div>
  );
}
