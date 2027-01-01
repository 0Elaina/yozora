import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { RotateCcw, Search } from "lucide-react";
import { motion } from "motion/react";
import { type FormEvent, type ReactNode, useEffect, useState } from "react";
import { AnimeCombobox } from "@/components/AnimeCombobox";
import { UserCombobox } from "@/components/UserCombobox";
import { ModerationDateRangeFilter } from "./ModerationDateRangeFilter";

const ALL_VALUE = "__ALL__";

export interface ModerationFilterCardProps {
  layoutScope: string;
  keyword: string;
  searchPlaceholder: string;
  status?: string;
  statusOptions: ReadonlyArray<{ value: string; label: string }>;
  animeId?: string;
  userId?: string;
  dateFrom?: string;
  dateTo?: string;
  hasFilters: boolean;
  extraFilters?: ReactNode;
  onSearch: (keyword: string) => void;
  onStatusChange: (status: string | null) => void;
  onAnimeChange: (animeId: string | null) => void;
  onUserChange: (userId: string | null) => void;
  onDateChange: (range: {
    dateFrom: string | null;
    dateTo: string | null;
  }) => void;
  onReset: () => void;
}

/** 社区治理通用多维筛选卡片（承载三页共有的关键词/状态/番剧/用户/日期筛选，差异项经 extraFilters 插入） */
export function ModerationFilterCard({
  layoutScope,
  keyword,
  searchPlaceholder,
  status,
  statusOptions,
  animeId,
  userId,
  dateFrom,
  dateTo,
  hasFilters,
  extraFilters,
  onSearch,
  onStatusChange,
  onAnimeChange,
  onUserChange,
  onDateChange,
  onReset,
}: ModerationFilterCardProps) {
  const [keywordInput, setKeywordInput] = useState(keyword);

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    onSearch(keywordInput);
  };

  return (
    <motion.section
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.22, ease: [0.22, 1, 0.36, 1] }}
      className="space-y-3 rounded-xl border border-border/80 bg-card p-4"
    >
      <div className="flex flex-wrap items-center gap-2.5">
        <form
          onSubmit={handleSubmit}
          className="flex min-w-60 flex-1 items-center gap-2 sm:max-w-sm"
        >
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={keywordInput}
              onChange={(event) => setKeywordInput(event.target.value)}
              placeholder={searchPlaceholder}
              maxLength={100}
              className="h-9 pl-9"
            />
          </div>
          <Button type="submit" variant="secondary" size="sm" className="h-9">
            搜索
          </Button>
        </form>

        <Select
          value={status ?? ALL_VALUE}
          onValueChange={(value) =>
            onStatusChange(value === ALL_VALUE ? null : value)
          }
        >
          <SelectTrigger className="h-9 w-32">
            <SelectValue placeholder="全部状态" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
            {statusOptions.map((opt) => (
              <SelectItem key={opt.value} value={opt.value}>
                {opt.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <AnimeCombobox
          value={animeId}
          onChange={onAnimeChange}
          className="w-56"
        />

        {extraFilters}

        {hasFilters && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-9 text-muted-foreground hover:text-foreground"
            onClick={onReset}
          >
            <RotateCcw className="mr-1.5 size-3.5" />
            重置筛选
          </Button>
        )}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2.5 border-t border-border/60 pt-3">
        <UserCombobox value={userId} onChange={onUserChange} className="w-56" />
        <ModerationDateRangeFilter
          dateFrom={dateFrom}
          dateTo={dateTo}
          layoutScope={layoutScope}
          onChange={onDateChange}
        />
      </div>
    </motion.section>
  );
}
