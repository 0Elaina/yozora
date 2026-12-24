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
        "flex flex-col items-center justify-center gap-3.5 px-6 text-center",
        fullScreen ? "yozora-canvas min-h-screen" : "py-28",
        className,
      )}
    >
      <BrandMark className="size-8" />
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
      initial={{ opacity: 0, y: 8 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
      className={cn("yozora-surface rounded-2xl p-8 sm:p-10", className)}
    >
      <div className="flex max-w-md flex-col items-start gap-3.5">
        <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
          {icon}
        </div>
        <div className="space-y-1">
          <h1 className="font-display text-xl font-semibold tracking-tight text-foreground">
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
