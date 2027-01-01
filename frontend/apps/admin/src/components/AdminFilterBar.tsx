import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import { RotateCcw, SlidersHorizontal, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { type ReactNode, useState } from "react";

export interface FilterSummaryChip {
  key: string;
  label: string;
  onRemove: () => void;
}

export interface AdminFilterBarProps {
  /** 首行主筛选区（关键词搜索与 1~2 个最高频条件） */
  children: ReactNode;
  /** 可折叠的次要/高级筛选面板 */
  advancedFilters?: ReactNode;
  /** 已生效的高级筛选数量（用于按钮角标提示） */
  advancedCount?: number;
  /** 面板收起时展示的已选高级筛选芯片 */
  activeChips?: readonly FilterSummaryChip[];
  /** 是否存在任意筛选条件（控制重置按钮可见性） */
  hasFilters?: boolean;
  onReset?: () => void;
  /** 勾选行后显示的批量操作条 */
  batchBar?: ReactNode;
  className?: string;
}

/** 管理端统一折叠式筛选工具栏（首行保持极简单行，低频条件平滑折叠展开） */
export function AdminFilterBar({
  children,
  advancedFilters,
  advancedCount = 0,
  activeChips = [],
  hasFilters = false,
  onReset,
  batchBar,
  className,
}: AdminFilterBarProps) {
  const [expanded, setExpanded] = useState(false);

  return (
    <section className={cn("space-y-3", className)}>
      <div className="flex flex-wrap items-center justify-between gap-2.5">
        <div className="flex min-w-0 flex-1 flex-wrap items-center gap-2.5">
          {children}
        </div>

        <div className="flex shrink-0 items-center gap-2">
          {advancedFilters && (
            <Button
              type="button"
              size="sm"
              variant={expanded || advancedCount > 0 ? "secondary" : "outline"}
              onClick={() => setExpanded((prev) => !prev)}
              className={cn(
                "h-9 gap-1.5 rounded-lg bg-card px-3 text-sm",
                advancedCount > 0 &&
                  "border border-primary/35 bg-primary/10 text-primary hover:bg-primary/15",
              )}
            >
              <SlidersHorizontal className="size-3.5" />
              <span>筛选</span>
              {advancedCount > 0 && (
                <span className="font-mono text-xs">{advancedCount}</span>
              )}
            </Button>
          )}

          {hasFilters && onReset && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={onReset}
              className="h-9 px-2.5 text-sm text-muted-foreground hover:text-foreground"
            >
              <RotateCcw className="mr-1.5 size-3.5" />
              重置
            </Button>
          )}
        </div>
      </div>

      {!expanded && activeChips.length > 0 && (
        <div className="flex flex-wrap items-center gap-1.5">
          {activeChips.map((chip) => (
            <button
              key={chip.key}
              type="button"
              onClick={chip.onRemove}
              className="inline-flex items-center gap-1.5 rounded-full border border-primary/25 bg-primary/8 px-2.5 py-0.5 text-xs text-primary transition-colors hover:bg-primary/15"
            >
              <span>{chip.label}</span>
              <X className="size-3" />
            </button>
          ))}
        </div>
      )}

      <AnimatePresence initial={false}>
        {expanded && advancedFilters && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            className="overflow-hidden"
          >
            <div className="admin-card rounded-2xl p-4">{advancedFilters}</div>
          </motion.div>
        )}
      </AnimatePresence>

      <AnimatePresence initial={false}>
        {batchBar && (
          <motion.div
            key="batch-bar"
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -4 }}
            transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
          >
            {batchBar}
          </motion.div>
        )}
      </AnimatePresence>
    </section>
  );
}
