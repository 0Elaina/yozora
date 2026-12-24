import { cn } from "@yozora/ui/lib/utils";
import { Loader2 } from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { BrandMark } from "./brand-mark";

export interface PageLoadingProps {
  label?: string;
  fullScreen?: boolean;
  className?: string;
}

/** 统一页面级加载态 */
export function PageLoading({
  label = "加载中...",
  fullScreen = true,
  className,
}: PageLoadingProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center gap-4 px-6 text-center",
        fullScreen ? "yozora-starfield min-h-screen bg-background" : "py-24",
        className,
      )}
    >
      <div className="relative flex items-center justify-center">
        <div className="absolute size-16 animate-pulse rounded-full bg-primary/20 blur-xl" />
        <BrandMark className="relative size-9" />
      </div>
      <div className="flex items-center gap-2 text-sm text-muted-foreground">
        <Loader2 className="size-4 animate-spin text-primary" />
        <span>{label}</span>
      </div>
    </div>
  );
}

export interface StateViewProps {
  icon: ReactNode;
  title: string;
  description?: string;
  action?: ReactNode;
  className?: string;
}

/** 统一空态、404 与模块占位视图 */
export function StateView({
  icon,
  title,
  description,
  action,
  className,
}: StateViewProps) {
  return (
    <motion.section
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, ease: "easeOut" }}
      className={cn(
        "yozora-surface relative overflow-hidden rounded-2xl border border-border/80 p-8 sm:p-10",
        className,
      )}
    >
      <div className="pointer-events-none absolute -top-24 -right-16 size-64 rounded-full bg-primary/14 blur-3xl" />
      <div className="pointer-events-none absolute -bottom-24 left-1/3 size-52 rounded-full bg-starlight/10 blur-3xl" />

      <div className="relative flex max-w-md flex-col items-start gap-4">
        <div className="flex size-11 items-center justify-center rounded-xl border border-primary/25 bg-primary/12 text-primary shadow-sm shadow-primary/15">
          {icon}
        </div>
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-semibold tracking-tight text-foreground">
            {title}
          </h1>
          {description && (
            <p className="text-sm text-muted-foreground">{description}</p>
          )}
        </div>
        {action && <div className="pt-1">{action}</div>}
      </div>
    </motion.section>
  );
}
