import { Button } from "@yozora/ui/components/button";
import { Separator } from "@yozora/ui/components/separator";
import { CheckCircle2, EyeOff, Trash2, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";

export interface ModerationBatchBarProps {
  selectedCount: number;
  restrictLabel: string;
  submitting?: boolean;
  onBatchRestrict: () => void;
  onBatchRestore: () => void;
  onBatchDelete: () => void;
  onClearSelection: () => void;
}

/** 列表底部悬浮液态玻璃批量治理胶囊栏（仅在勾选行时弹簧浮现） */
export function ModerationBatchBar({
  selectedCount,
  restrictLabel,
  submitting = false,
  onBatchRestrict,
  onBatchRestore,
  onBatchDelete,
  onClearSelection,
}: ModerationBatchBarProps) {
  return (
    <AnimatePresence>
      {selectedCount > 0 && (
        <div className="pointer-events-none fixed inset-x-0 bottom-5 z-40 flex justify-center px-4">
          <motion.div
            initial={{ opacity: 0, y: 20, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 16, scale: 0.96 }}
            transition={{ type: "spring", stiffness: 420, damping: 30 }}
            className="yozora-toast-glass pointer-events-auto flex flex-wrap items-center gap-2 rounded-full px-4 py-2"
          >
            <span className="pl-1 text-sm font-medium text-foreground">
              已选{" "}
              <span className="font-mono font-semibold text-primary">
                {selectedCount}
              </span>{" "}
              项
            </span>

            <Separator orientation="vertical" className="mx-1 h-4" />

            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 rounded-full"
              disabled={submitting}
              onClick={onBatchRestrict}
            >
              <EyeOff className="mr-1.5 size-3.5" />
              批量{restrictLabel}
            </Button>

            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 rounded-full"
              disabled={submitting}
              onClick={onBatchRestore}
            >
              <CheckCircle2 className="mr-1.5 size-3.5" />
              批量恢复
            </Button>

            <Button
              type="button"
              variant="destructive"
              size="sm"
              className="h-8 rounded-full"
              disabled={submitting}
              onClick={onBatchDelete}
            >
              <Trash2 className="mr-1.5 size-3.5" />
              批量删除
            </Button>

            <Button
              type="button"
              variant="ghost"
              size="icon"
              className="size-8 rounded-full text-muted-foreground hover:text-foreground"
              aria-label="取消选择"
              disabled={submitting}
              onClick={onClearSelection}
            >
              <X className="size-4" />
            </Button>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  );
}
