import { cn } from "@yozora/ui/lib/utils";
import { Loader2 } from "lucide-react";
import type { ReactNode } from "react";
import { Badge } from "./badge";
import { BrandMark } from "./brand-mark";

export interface PageLoadingProps {
  label?: string;
  fullScreen?: boolean;
  className?: string;
}

/** 统一页面级加载态 */
export function PageLoading({
  label = "正在同步会话状态...",
  fullScreen = true,
  className,
}: PageLoadingProps) {
  return (
    <div
      className={cn(
        "flex flex-col items-center justify-center gap-4 px-6 text-center",
        fullScreen ? "min-h-screen yozora-starfield bg-background" : "py-24",
        className,
      )}
    >
      <div className="relative flex items-center justify-center">
        <div className="absolute size-16 rounded-full bg-primary/15 blur-xl" />
        <BrandMark className="relative size-11" />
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
  eyebrow?: string;
  title: string;
  description: string;
  action?: ReactNode;
  className?: string;
}

/** 统一空态、错误态、404 与模块占位视图 */
export function StateView({
  icon,
  eyebrow,
  title,
  description,
  action,
  className,
}: StateViewProps) {
  return (
    <section
      className={cn(
        "relative overflow-hidden rounded-2xl border border-border/80 bg-card/85 p-8 sm:p-10",
        className,
      )}
    >
      <div className="pointer-events-none absolute -top-20 -right-16 size-56 rounded-full bg-primary/10 blur-3xl" />
      <div className="relative flex max-w-xl flex-col items-start gap-4">
        <div className="flex items-center gap-3">
          <div className="flex size-11 items-center justify-center rounded-xl border border-primary/20 bg-primary/10 text-primary">
            {icon}
          </div>
          {eyebrow && (
            <Badge
              variant="outline"
              className="border-primary/25 bg-primary/5 font-mono text-[11px] tracking-wider text-primary uppercase"
            >
              {eyebrow}
            </Badge>
          )}
        </div>
        <div className="space-y-1.5">
          <h1 className="font-display text-2xl font-semibold tracking-tight text-foreground">
            {title}
          </h1>
          <p className="text-sm leading-relaxed text-muted-foreground">
            {description}
          </p>
        </div>
        {action && <div className="pt-1">{action}</div>}
      </div>
    </section>
  );
}
