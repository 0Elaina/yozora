import { DatePicker } from "@yozora/ui/components/date-picker";
import { cn } from "@yozora/ui/lib/utils";
import { motion } from "motion/react";
import { toast } from "sonner";
import {
  DATE_RANGE_PRESETS,
  type DateRangePreset,
  detectDatePreset,
  getDatePresetRange,
} from "../lib/moderation-utils";

export interface ModerationDateRangeFilterProps {
  dateFrom?: string;
  dateTo?: string;
  layoutScope: string;
  onChange: (next: { dateFrom: string | null; dateTo: string | null }) => void;
}

/** 社区治理通用自然日区间筛选器（复用 @yozora/ui DatePicker 与快捷预设） */
export function ModerationDateRangeFilter({
  dateFrom,
  dateTo,
  layoutScope,
  onChange,
}: ModerationDateRangeFilterProps) {
  const activePreset = detectDatePreset(dateFrom, dateTo);

  const handlePresetClick = (preset: DateRangePreset) => {
    if (activePreset === preset) {
      onChange({ dateFrom: null, dateTo: null });
      return;
    }
    const range = getDatePresetRange(preset);
    onChange({ dateFrom: range.dateFrom, dateTo: range.dateTo });
  };

  const handleFromChange = (nextFrom: string) => {
    if (!nextFrom) {
      onChange({ dateFrom: null, dateTo: dateTo ?? null });
      return;
    }
    if (dateTo && nextFrom > dateTo) {
      toast.warning("开始日期不能晚于结束日期，已自动同步结束日期");
      onChange({ dateFrom: nextFrom, dateTo: nextFrom });
      return;
    }
    onChange({ dateFrom: nextFrom, dateTo: dateTo ?? null });
  };

  const handleToChange = (nextTo: string) => {
    if (!nextTo) {
      onChange({ dateFrom: dateFrom ?? null, dateTo: null });
      return;
    }
    if (dateFrom && nextTo < dateFrom) {
      toast.warning("结束日期不能早于开始日期，已自动同步开始日期");
      onChange({ dateFrom: nextTo, dateTo: nextTo });
      return;
    }
    onChange({ dateFrom: dateFrom ?? null, dateTo: nextTo });
  };

  return (
    <div className="flex flex-wrap items-center gap-2">
      <div className="inline-flex items-center rounded-lg border border-border/80 bg-muted/45 p-0.5">
        {DATE_RANGE_PRESETS.map((preset) => {
          const active = activePreset === preset.key;
          return (
            <button
              key={preset.key}
              type="button"
              onClick={() => handlePresetClick(preset.key)}
              className={cn(
                "relative rounded-md px-2.5 py-1 text-xs font-medium transition-colors",
                active
                  ? "text-foreground"
                  : "text-muted-foreground hover:text-foreground",
              )}
            >
              {active && (
                <motion.span
                  layoutId={`date-preset-${layoutScope}`}
                  transition={{ type: "spring", stiffness: 420, damping: 32 }}
                  className="absolute inset-0 rounded-md bg-card shadow-xs ring-1 ring-border/70"
                />
              )}
              <span className="relative z-10">{preset.label}</span>
            </button>
          );
        })}
      </div>

      <div className="flex flex-wrap items-center gap-1.5">
        <DatePicker
          value={dateFrom}
          onChange={handleFromChange}
          placeholder="开始日期"
          allowClear
          disableFuture
          className="w-40"
        />
        <span className="text-xs text-muted-foreground">至</span>
        <DatePicker
          value={dateTo}
          onChange={handleToChange}
          placeholder="结束日期"
          allowClear
          disableFuture
          className="w-40"
        />
      </div>
    </div>
  );
}
