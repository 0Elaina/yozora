import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Search } from "lucide-react";
import { type FormEvent, type ReactNode, useEffect, useState } from "react";
import {
  AdminFilterBar,
  type FilterSummaryChip,
} from "@/components/AdminFilterBar";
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
  extraChips?: readonly FilterSummaryChip[];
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

/** 社区治理通用折叠筛选栏（首行留搜索与状态，番剧/用户/日期与专属条件收进抽屉） */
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
  extraChips = [],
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

  const activeChips: FilterSummaryChip[] = [
    ...(animeId
      ? [
          {
            key: `anime-${animeId}`,
            label: `番剧 #${animeId}`,
            onRemove: () => onAnimeChange(null),
          },
        ]
      : []),
    ...(userId
      ? [
          {
            key: `user-${userId}`,
            label: `用户 #${userId}`,
            onRemove: () => onUserChange(null),
          },
        ]
      : []),
    ...(dateFrom || dateTo
      ? [
          {
            key: `date-${dateFrom ?? ""}-${dateTo ?? ""}`,
            label: `日期：${dateFrom ?? "起"} ~ ${dateTo ?? "止"}`,
            onRemove: () => onDateChange({ dateFrom: null, dateTo: null }),
          },
        ]
      : []),
    ...extraChips,
  ];

  return (
    <AdminFilterBar
      hasFilters={hasFilters}
      advancedCount={activeChips.length}
      activeChips={activeChips}
      onReset={onReset}
      advancedFilters={
        <div className="space-y-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <AnimeCombobox
              value={animeId}
              onChange={onAnimeChange}
              className="w-56 bg-background"
            />
            <UserCombobox
              value={userId}
              onChange={onUserChange}
              className="w-56 bg-background"
            />
            {extraFilters}
          </div>
          <div className="border-t border-border/55 pt-3">
            <ModerationDateRangeFilter
              dateFrom={dateFrom}
              dateTo={dateTo}
              layoutScope={layoutScope}
              onChange={onDateChange}
            />
          </div>
        </div>
      }
    >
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
    </AdminFilterBar>
  );
}
