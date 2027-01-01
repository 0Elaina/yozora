import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { RotateCcw, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";

export interface ActiveFilterChip {
  key: string;
  label: string;
  onRemove: () => void;
}

export interface ModerationFilterChipsProps {
  chips: ActiveFilterChip[];
  onResetAll: () => void;
}

/** 当前生效筛选条件的动效标签条 */
export function ModerationFilterChips({
  chips,
  onResetAll,
}: ModerationFilterChipsProps) {
  return (
    <AnimatePresence initial={false}>
      {chips.length > 0 && (
        <motion.div
          initial={{ opacity: 0, height: 0 }}
          animate={{ opacity: 1, height: "auto" }}
          exit={{ opacity: 0, height: 0 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
          className="overflow-hidden"
        >
          <div className="flex flex-wrap items-center gap-1.5 pt-1">
            <AnimatePresence mode="popLayout">
              {chips.map((chip) => (
                <motion.div
                  key={chip.key}
                  layout
                  initial={{ opacity: 0, scale: 0.9 }}
                  animate={{ opacity: 1, scale: 1 }}
                  exit={{ opacity: 0, scale: 0.9 }}
                  transition={{ duration: 0.16 }}
                >
                  <Badge
                    variant="secondary"
                    className="gap-1 rounded-full py-1 pr-1.5 pl-2.5 text-xs font-normal"
                  >
                    <span>{chip.label}</span>
                    <button
                      type="button"
                      aria-label={`移除筛选 ${chip.label}`}
                      onClick={chip.onRemove}
                      className="rounded-full p-0.5 text-muted-foreground transition-colors hover:bg-background/80 hover:text-foreground"
                    >
                      <X className="size-3" />
                    </button>
                  </Badge>
                </motion.div>
              ))}
            </AnimatePresence>

            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 rounded-full px-2.5 text-xs text-muted-foreground hover:text-foreground"
              onClick={onResetAll}
            >
              <RotateCcw className="mr-1 size-3" />
              清空全部
            </Button>
          </div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
