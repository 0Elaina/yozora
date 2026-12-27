import {
  type AdminCategory,
  ANIME_REGION_LABELS,
  ANIME_REGIONS,
  ANIME_SEASON_LABELS,
  ANIME_SEASONS,
  ANIME_YEAR_MAX,
  ANIME_YEAR_MIN,
  type AnimeRegion,
  type AnimeSeason,
  BROADCAST_STATUS_LABELS,
  BROADCAST_STATUSES,
  type BroadcastStatus,
  type ManageablePublishStatus,
  PUBLISH_STATUS_LABELS,
  PUBLISH_STATUSES,
  type PublishStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Search, X } from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";
import { toast } from "sonner";

const ALL_VALUE = "ALL";

export interface AnimesToolbarProps {
  categories: AdminCategory[];
  keyword: string;
  categoryId: string | undefined;
  publishStatus: PublishStatus | undefined;
  broadcastStatus: BroadcastStatus | undefined;
  region: AnimeRegion | undefined;
  season: AnimeSeason | undefined;
  year: number | undefined;
  selectedCount: number;
  submitting: boolean;
  onSearch: (keyword: string, year: number | null) => void;
  onFilterChange: (patch: {
    categoryId?: string | null;
    publishStatus?: PublishStatus | null;
    broadcastStatus?: BroadcastStatus | null;
    region?: AnimeRegion | null;
    season?: AnimeSeason | null;
  }) => void;
  onReset: () => void;
  onBatchPublishStatus: (status: ManageablePublishStatus) => void;
  onBatchDelete: () => void;
  onClearSelection: () => void;
}

export function AnimesToolbar({
  categories,
  keyword,
  categoryId,
  publishStatus,
  broadcastStatus,
  region,
  season,
  year,
  selectedCount,
  submitting,
  onSearch,
  onFilterChange,
  onReset,
  onBatchPublishStatus,
  onBatchDelete,
  onClearSelection,
}: AnimesToolbarProps) {
  const [keywordInput, setKeywordInput] = useState(keyword);
  const [yearInput, setYearInput] = useState(year ? String(year) : "");

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

  useEffect(() => {
    setYearInput(year ? String(year) : "");
  }, [year]);

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    const trimmedYear = yearInput.trim();
    if (!trimmedYear) {
      onSearch(keywordInput, null);
      return;
    }
    if (!/^\d{4}$/.test(trimmedYear)) {
      toast.error(`年份须为 ${ANIME_YEAR_MIN}~${ANIME_YEAR_MAX} 的四位整数`);
      return;
    }
    const parsedYear = Number.parseInt(trimmedYear, 10);
    if (parsedYear < ANIME_YEAR_MIN || parsedYear > ANIME_YEAR_MAX) {
      toast.error(`年份须在 ${ANIME_YEAR_MIN}~${ANIME_YEAR_MAX} 之间`);
      return;
    }
    onSearch(keywordInput, parsedYear);
  };

  const hasFilters = Boolean(
    keyword ||
      categoryId ||
      publishStatus ||
      broadcastStatus ||
      region ||
      season ||
      year !== undefined,
  );

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        <form
          onSubmit={handleSubmit}
          className="flex flex-wrap items-center gap-2"
        >
          <div className="relative w-60">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={keywordInput}
              onChange={(event) => setKeywordInput(event.target.value)}
              placeholder="标题、原名、别名或制作公司"
              maxLength={100}
              className="pl-9"
            />
          </div>
          <Input
            value={yearInput}
            onChange={(event) => setYearInput(event.target.value)}
            inputMode="numeric"
            maxLength={4}
            placeholder="年份"
            aria-label="筛选首播年份"
            className="w-22 font-mono"
          />
          <Button type="submit" variant="secondary" size="sm" className="h-9">
            搜索
          </Button>
        </form>

        <Select
          value={categoryId ?? ALL_VALUE}
          onValueChange={(value) =>
            onFilterChange({ categoryId: value === ALL_VALUE ? null : value })
          }
        >
          <SelectTrigger className="w-32">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部分类</SelectItem>
            {categories.map((item) => (
              <SelectItem key={item.id} value={item.id}>
                {item.name}
                {item.status === "DISABLED" ? "（停用）" : ""}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={publishStatus ?? ALL_VALUE}
          onValueChange={(value) =>
            onFilterChange({
              publishStatus:
                value === ALL_VALUE ? null : (value as PublishStatus),
            })
          }
        >
          <SelectTrigger className="w-28">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>上下架</SelectItem>
            {PUBLISH_STATUSES.map((item) => (
              <SelectItem key={item} value={item}>
                {PUBLISH_STATUS_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={broadcastStatus ?? ALL_VALUE}
          onValueChange={(value) =>
            onFilterChange({
              broadcastStatus:
                value === ALL_VALUE ? null : (value as BroadcastStatus),
            })
          }
        >
          <SelectTrigger className="w-30">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>连载状态</SelectItem>
            {BROADCAST_STATUSES.map((item) => (
              <SelectItem key={item} value={item}>
                {BROADCAST_STATUS_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={region ?? ALL_VALUE}
          onValueChange={(value) =>
            onFilterChange({
              region: value === ALL_VALUE ? null : (value as AnimeRegion),
            })
          }
        >
          <SelectTrigger className="w-26">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部地区</SelectItem>
            {ANIME_REGIONS.map((item) => (
              <SelectItem key={item} value={item}>
                {ANIME_REGION_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={season ?? ALL_VALUE}
          onValueChange={(value) =>
            onFilterChange({
              season: value === ALL_VALUE ? null : (value as AnimeSeason),
            })
          }
        >
          <SelectTrigger className="w-26">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部季度</SelectItem>
            {ANIME_SEASONS.map((item) => (
              <SelectItem key={item} value={item}>
                {ANIME_SEASON_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        {hasFilters && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={() => {
              setKeywordInput("");
              setYearInput("");
              onReset();
            }}
          >
            <X className="mr-1 size-3.5" />
            重置
          </Button>
        )}
      </div>

      {selectedCount > 0 && (
        <div className="flex flex-wrap items-center gap-2 rounded-lg border border-border/80 bg-muted/50 px-3 py-1.5 text-sm">
          <span className="text-muted-foreground">已选 {selectedCount} 项</span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="h-7 px-2.5 text-xs"
            disabled={submitting}
            onClick={() => onBatchPublishStatus("PUBLISHED")}
          >
            批量上架
          </Button>
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="h-7 px-2.5 text-xs"
            disabled={submitting}
            onClick={() => onBatchPublishStatus("OFFLINE")}
          >
            批量下架
          </Button>
          <Button
            type="button"
            variant="destructive"
            size="sm"
            className="h-7 px-2.5 text-xs"
            disabled={submitting}
            onClick={onBatchDelete}
          >
            批量删除
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-7 px-2 text-xs text-muted-foreground"
            onClick={onClearSelection}
          >
            取消
          </Button>
        </div>
      )}
    </div>
  );
}
