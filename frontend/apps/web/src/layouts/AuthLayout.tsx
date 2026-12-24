import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { ArrowLeft } from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { Link } from "react-router";

export interface AuthLayoutProps {
  title: string;
  children: ReactNode;
}

/** 居中夜空光影单卡认证布局 */
export function AuthLayout({ title, children }: AuthLayoutProps) {
  return (
    <div className="yozora-starfield relative flex min-h-screen flex-col justify-between overflow-hidden bg-background p-6 text-foreground">
      {/* 星轨与氛围光晕背景层 */}
      <div className="pointer-events-none fixed inset-0 flex items-center justify-center overflow-hidden">
        <div className="absolute size-[520px] rounded-full bg-primary/14 blur-[110px]" />
        <div className="absolute translate-x-36 -translate-y-24 size-72 rounded-full bg-starlight/14 blur-[90px]" />
        <svg
          aria-hidden="true"
          viewBox="0 0 720 720"
          className="size-[680px] opacity-28"
        >
          <circle
            cx="360"
            cy="360"
            r="280"
            fill="none"
            stroke="var(--primary)"
            strokeWidth="1"
            strokeDasharray="4 10"
          />
          <circle
            cx="360"
            cy="360"
            r="205"
            fill="none"
            stroke="var(--starlight)"
            strokeWidth="1"
            strokeOpacity="0.6"
          />
          <circle cx="640" cy="360" r="3.5" fill="var(--starlight)" />
          <circle cx="162" cy="162" r="3" fill="var(--aurora)" />
          <circle cx="515" cy="545" r="2.5" fill="var(--primary)" />
        </svg>
      </div>

      <div className="relative z-10 mx-auto flex w-full max-w-5xl items-center justify-between">
        <Button
          variant="ghost"
          size="sm"
          asChild
          className="gap-1.5 rounded-full text-muted-foreground hover:text-foreground"
        >
          <Link to="/">
            <ArrowLeft className="size-4" />
            返回首页
          </Link>
        </Button>
        <ThemeToggle className="rounded-full" />
      </div>

      <motion.div
        initial={{ opacity: 0, y: 14, scale: 0.985 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.3, ease: [0.22, 1, 0.36, 1] }}
        className="relative z-10 mx-auto my-auto flex w-full max-w-[396px] flex-col items-center py-10"
      >
        <Link
          to="/"
          className="mb-7 transition-transform duration-200 hover:scale-[1.03]"
        >
          <BrandLogo />
        </Link>

        <div className="yozora-surface relative w-full overflow-hidden rounded-2xl border border-border/80 p-7 sm:p-8">
          <div className="pointer-events-none absolute inset-x-8 top-0 h-px bg-linear-to-r from-transparent via-primary/70 to-transparent" />
          <h1 className="mb-6 font-display text-xl font-semibold tracking-tight text-foreground">
            {title}
          </h1>
          {children}
        </div>
      </motion.div>

      <div className="h-6" />
    </div>
  );
}
