import { cn } from "@yozora/ui/lib/utils";
import { ArrowLeft } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router";

export interface AdminPageHeaderProps {
  title: string;
  backTo?: string;
  backLabel?: string;
  badge?: ReactNode;
  context?: ReactNode;
  actions?: ReactNode;
  className?: string;
}

/** 管理端统一极简页头（聚焦标题、可选上下文徽标与操作按钮，去除冗长描述废话） */
export function AdminPageHeader({
  title,
  backTo,
  backLabel = "返回",
  badge,
  context,
  actions,
  className,
}: AdminPageHeaderProps) {
  return (
    <header
      className={cn(
        "flex flex-wrap items-center justify-between gap-4",
        className,
      )}
    >
      <div className="min-w-0 space-y-1">
        {backTo && (
          <Link
            to={backTo}
            className="inline-flex items-center gap-1.5 text-[13px] text-muted-foreground transition-colors hover:text-foreground"
          >
            <ArrowLeft className="size-3.5" />
            <span>{backLabel}</span>
          </Link>
        )}
        <div className="flex flex-wrap items-center gap-2.5">
          <h1 className="font-display text-[22px] font-semibold text-foreground">
            {title}
          </h1>
          {badge}
        </div>
        {context && (
          <div className="text-[13px] text-muted-foreground">{context}</div>
        )}
      </div>

      {actions && (
        <div className="flex flex-wrap items-center gap-2">{actions}</div>
      )}
    </header>
  );
}
