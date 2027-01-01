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
import { Search } from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";
import { toast } from "sonner";
import {
  AdminFilterBar,
  type FilterSummaryChip,
} from "@/components/AdminFilterBar";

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
  onFilterChange: (patch: {
    keyword?: string | null;
    categoryId?: string | null;
    publishStatus?: PublishStatus | null;
    broadcastStatus?: BroadcastStatus | null;
    region?: AnimeRegion | null;
    season?: AnimeSeason | null;
    year?: number | null;
  }) => void;
  onReset: () => void;
  onBatchPublishStatus: (status: ManageablePublishStatus) => void;
  onBatchDelete: () => void;
  onClearSelection: () => void;
}

/** 番剧列表精简筛选栏（首行留搜索、上下架与分类，连载/地区/季度/年份平滑折叠） */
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

  const handleKeywordSubmit = (event: FormEvent) => {
    event.preventDefault();
    onFilterChange({ keyword: keywordInput.trim() || null });
  };

  const handleYearSubmit = (event: FormEvent) => {
    event.preventDefault();
    const trimmedYear = yearInput.trim();
    if (!trimmedYear) {
      onFilterChange({ year: null });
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
    onFilterChange({ year: parsedYear });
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

  const activeChips: FilterSummaryChip[] = [
    ...(broadcastStatus
      ? [
          {
            key: `broadcast-${broadcastStatus}`,
            label: `连载：${BROADCAST_STATUS_LABELS[broadcastStatus]}`,
            onRemove: () => onFilterChange({ broadcastStatus: null }),
          },
        ]
      : []),
    ...(region
      ? [
          {
            key: `region-${region}`,
            label: `地区：${ANIME_REGION_LABELS[region]}`,
            onRemove: () => onFilterChange({ region: null }),
          },
        ]
      : []),
    ...(season
      ? [
          {
            key: `season-${season}`,
            label: `季度：${ANIME_SEASON_LABELS[season]}`,
            onRemove: () => onFilterChange({ season: null }),
          },
        ]
      : []),
    ...(year !== undefined
      ? [
          {
            key: `year-${year}`,
            label: `${year} 年`,
            onRemove: () => {
              setYearInput("");
              onFilterChange({ year: null });
            },
          },
        ]
      : []),
  ];

  const batchBar =
    selectedCount > 0 ? (
      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-border/75 bg-muted/40 px-4 py-2 text-[13px]">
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
    ) : null;

  return (
    <AdminFilterBar
      hasFilters={hasFilters}
      advancedCount={activeChips.length}
      activeChips={activeChips}
      onReset={() => {
        setKeywordInput("");
        setYearInput("");
        onReset();
      }}
      batchBar={batchBar}
      advancedFilters={
        <div className="flex flex-wrap items-center gap-2.5">
          <Select
            value={broadcastStatus ?? ALL_VALUE}
            onValueChange={(value) =>
              onFilterChange({
                broadcastStatus:
                  value === ALL_VALUE ? null : (value as BroadcastStatus),
              })
            }
          >
            <SelectTrigger className="h-9 w-32 bg-background">
              <SelectValue />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部连载</SelectItem>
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
            <SelectTrigger className="h-9 w-28 bg-background">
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
            <SelectTrigger className="h-9 w-28 bg-background">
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

          <form onSubmit={handleYearSubmit} className="flex items-center gap-2">
            <Input
              value={yearInput}
              onChange={(event) => setYearInput(event.target.value)}
              inputMode="numeric"
              maxLength={4}
              placeholder="首播年份"
              aria-label="筛选首播年份"
              className="h-9 w-26 bg-background font-mono"
            />
            <Button type="submit" variant="secondary" size="sm" className="h-9">
              应用年份
            </Button>
          </form>
        </div>
      }
    >
      <form
        onSubmit={handleKeywordSubmit}
        className="flex min-w-60 flex-1 items-center gap-2 sm:max-w-sm"
      >
        <div className="relative flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={keywordInput}
            onChange={(event) => setKeywordInput(event.target.value)}
            placeholder="搜索标题、原名、别名或制作公司"
            maxLength={100}
            className="h-9 pl-9"
          />
        </div>
        <Button type="submit" variant="secondary" size="sm" className="h-9">
          搜索
        </Button>
      </form>

      <Select
        value={publishStatus ?? ALL_VALUE}
        onValueChange={(value) =>
          onFilterChange({
            publishStatus:
              value === ALL_VALUE ? null : (value as PublishStatus),
          })
        }
      >
        <SelectTrigger className="h-9 w-30">
          <SelectValue />
        </SelectTrigger>
        <SelectContent>
          <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
          {PUBLISH_STATUSES.map((item) => (
            <SelectItem key={item} value={item}>
              {PUBLISH_STATUS_LABELS[item]}
            </SelectItem>
          ))}
        </SelectContent>
      </Select>

      <Select
        value={categoryId ?? ALL_VALUE}
        onValueChange={(value) =>
          onFilterChange({ categoryId: value === ALL_VALUE ? null : value })
        }
      >
        <SelectTrigger className="h-9 w-34">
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
    </AdminFilterBar>
  );
}
