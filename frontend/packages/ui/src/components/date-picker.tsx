import { Button } from "@yozora/ui/components/button";
import { Calendar } from "@yozora/ui/components/calendar";
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@yozora/ui/components/popover";
import { cn } from "@yozora/ui/lib/utils";
import { CalendarIcon, X } from "lucide-react";
import { useState } from "react";
import { zhCN } from "react-day-picker/locale";

export interface DatePickerProps {
  id?: string;
  /** ISO 日期字符串（YYYY-MM-DD），空字符串或 undefined 表示未选择 */
  value?: string;
  onChange: (value: string) => void;
  placeholder?: string;
  disabled?: boolean;
  allowClear?: boolean;
  startYear?: number;
  endYear?: number;
  disableFuture?: boolean;
  "aria-invalid"?: boolean;
  className?: string;
}

function parseIsoDate(value: string | undefined): Date | undefined {
  if (!value) return undefined;
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  if (!match) return undefined;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(year, month - 1, day);
  if (
    date.getFullYear() !== year ||
    date.getMonth() !== month - 1 ||
    date.getDate() !== day
  ) {
    return undefined;
  }
  return date;
}

function formatIsoDate(date: Date): string {
  const year = String(date.getFullYear()).padStart(4, "0");
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

/** 跨端通用日期选择器（基于 shadcn Popover + Calendar，支持年月快速下拉与一键清空） */
export function DatePicker({
  id,
  value,
  onChange,
  placeholder = "选择日期",
  disabled = false,
  allowClear = false,
  startYear = 1920,
  endYear = new Date().getFullYear(),
  disableFuture = false,
  "aria-invalid": ariaInvalid,
  className,
}: DatePickerProps) {
  const [open, setOpen] = useState(false);
  const selectedDate = parseIsoDate(value);

  const today = new Date();
  today.setHours(23, 59, 59, 999);

  return (
    <div className={cn("flex items-center gap-1.5", className)}>
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger asChild>
          <Button
            id={id}
            type="button"
            variant="outline"
            disabled={disabled}
            aria-invalid={ariaInvalid}
            className={cn(
              "min-w-0 flex-1 justify-start font-normal",
              !selectedDate && "text-muted-foreground",
            )}
          >
            <CalendarIcon className="mr-2 size-4 shrink-0 text-muted-foreground" />
            <span
              className={cn("truncate text-sm", selectedDate && "font-mono")}
            >
              {selectedDate ? formatIsoDate(selectedDate) : placeholder}
            </span>
          </Button>
        </PopoverTrigger>
        <PopoverContent align="start" className="w-auto p-0">
          <Calendar
            mode="single"
            locale={zhCN}
            captionLayout="dropdown"
            reverseYears={disableFuture}
            startMonth={new Date(startYear, 0)}
            endMonth={new Date(endYear, 11)}
            selected={selectedDate}
            defaultMonth={selectedDate ?? new Date()}
            disabled={disableFuture ? { after: today } : undefined}
            formatters={{
              formatMonthDropdown: (date) => `${date.getMonth() + 1}月`,
              formatYearDropdown: (date) => `${date.getFullYear()}年`,
            }}
            onSelect={(nextDate) => {
              if (!nextDate) return;
              onChange(formatIsoDate(nextDate));
              setOpen(false);
            }}
          />
        </PopoverContent>
      </Popover>

      {allowClear && value && (
        <Button
          type="button"
          variant="ghost"
          size="icon"
          disabled={disabled}
          aria-label="清空日期"
          onClick={() => onChange("")}
        >
          <X className="size-4" />
        </Button>
      )}
    </div>
  );
}
