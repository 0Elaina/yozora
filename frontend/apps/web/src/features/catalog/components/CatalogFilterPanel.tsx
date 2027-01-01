import {
  ANIME_REGION_LABELS,
  ANIME_REGIONS,
  ANIME_SEARCH_SORT_LABELS,
  ANIME_SEARCH_TAG_MAX,
  ANIME_SEASON_LABELS,
  ANIME_SEASONS,
  type AnimeRegion,
  type AnimeSearchSort,
  type AnimeSeason,
  BROADCAST_STATUS_LABELS,
  BROADCAST_STATUSES,
  type BroadcastStatus,
  type PublicCategory,
  type PublicTag,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { cn } from "@yozora/ui/lib/utils";
import { ChevronDown, ChevronUp, RotateCcw } from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { toast } from "sonner";

const ALL_VALUE = "__ALL__";
const CURRENT_YEAR = new Date().getFullYear();
const YEAR_OPTIONS = Array.from(
  { length: 30 },
  (_, idx) => CURRENT_YEAR + 1 - idx,
);
const INITIAL_TAG_VISIBLE = 14;

export interface CatalogFilterPanelProps {
  categories: PublicCategory[];
  tags: PublicTag[];
  keyword: string;
  categoryId?: string;
  tagIds: string[];
  year?: number;
  season?: AnimeSeason;
  region?: AnimeRegion;
  broadcastStatus?: BroadcastStatus;
  sort: AnimeSearchSort;
  hasFilters: boolean;
  onPatch: (
    patch: Record<string, string | string[] | null | undefined>,
  ) => void;
  onReset: () => void;
}

function FilterRow({
  label,
  children,
}: {
  label: string;
  children: React.ReactNode;
}) {
  return (
    <div className="flex flex-col gap-2 sm:flex-row sm:items-start sm:gap-4">
      <span className="w-12 shrink-0 pt-1 text-xs font-medium text-muted-foreground">
        {label}
      </span>
      <div className="flex min-w-0 flex-1 flex-wrap items-center gap-1.5">
        {children}
      </div>
    </div>
  );
}

function FilterPill({
  active,
  onClick,
  children,
}: {
  active: boolean;
  onClick: () => void;
  children: React.ReactNode;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className={cn(
        "rounded-full px-3 py-1 text-xs font-medium transition-colors",
        active
          ? "bg-primary text-primary-foreground"
          : "text-muted-foreground hover:bg-foreground/8 hover:text-foreground",
      )}
    >
      {children}
    </button>
  );
}

/** 番剧目录与搜索多维筛选与排序面板 */
export function CatalogFilterPanel({
  categories,
  tags,
  keyword,
  categoryId,
  tagIds,
  year,
  season,
  region,
  broadcastStatus,
  sort,
  hasFilters,
  onPatch,
  onReset,
}: CatalogFilterPanelProps) {
  const [tagsExpanded, setTagsExpanded] = useState(false);

  const visibleTags = tagsExpanded ? tags : tags.slice(0, INITIAL_TAG_VISIBLE);
  const sortOptions: AnimeSearchSort[] = keyword
    ? ["RELEVANCE", "HOT", "SCORE", "LATEST", "NEWEST"]
    : ["HOT", "SCORE", "LATEST", "NEWEST"];

  const toggleTag = (id: string) => {
    if (tagIds.includes(id)) {
      onPatch({ tagIds: tagIds.filter((t) => t !== id), page: null });
      return;
    }
    if (tagIds.length >= ANIME_SEARCH_TAG_MAX) {
      toast.info(`最多同时选择 ${ANIME_SEARCH_TAG_MAX} 个标签`);
      return;
    }
    onPatch({ tagIds: [...tagIds, id], page: null });
  };

  return (
    <section className="yozora-surface space-y-4 rounded-2xl p-5">
      <div className="space-y-3">
        {categories.length > 0 && (
          <FilterRow label="分类">
            <FilterPill
              active={!categoryId}
              onClick={() => onPatch({ categoryId: null, page: null })}
            >
              全部
            </FilterPill>
            {categories.map((cat) => (
              <FilterPill
                key={cat.id}
                active={categoryId === cat.id}
                onClick={() => onPatch({ categoryId: cat.id, page: null })}
              >
                {cat.name}
              </FilterPill>
            ))}
          </FilterRow>
        )}

        <FilterRow label="状态">
          <FilterPill
            active={!broadcastStatus}
            onClick={() => onPatch({ broadcastStatus: null, page: null })}
          >
            全部
          </FilterPill>
          {BROADCAST_STATUSES.map((st) => (
            <FilterPill
              key={st}
              active={broadcastStatus === st}
              onClick={() => onPatch({ broadcastStatus: st, page: null })}
            >
              {BROADCAST_STATUS_LABELS[st]}
            </FilterPill>
          ))}
        </FilterRow>

        <FilterRow label="地区">
          <FilterPill
            active={!region}
            onClick={() => onPatch({ region: null, page: null })}
          >
            全部
          </FilterPill>
          {ANIME_REGIONS.map((item) => (
            <FilterPill
              key={item}
              active={region === item}
              onClick={() => onPatch({ region: item, page: null })}
            >
              {ANIME_REGION_LABELS[item]}
            </FilterPill>
          ))}
        </FilterRow>

        <FilterRow label="时间">
          <Select
            value={year ? String(year) : ALL_VALUE}
            onValueChange={(value) =>
              onPatch({ year: value === ALL_VALUE ? null : value, page: null })
            }
          >
            <SelectTrigger className="h-8 w-28 rounded-full text-xs">
              <SelectValue placeholder="全部年份" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value={ALL_VALUE}>全部年份</SelectItem>
              {YEAR_OPTIONS.map((y) => (
                <SelectItem key={y} value={String(y)}>
                  {y} 年
                </SelectItem>
              ))}
            </SelectContent>
          </Select>

          <Select
            value={season ?? ALL_VALUE}
            onValueChange={(value) =>
              onPatch({
                season: value === ALL_VALUE ? null : value,
                page: null,
              })
            }
          >
            <SelectTrigger className="h-8 w-28 rounded-full text-xs">
              <SelectValue placeholder="全部季度" />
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
        </FilterRow>

        {tags.length > 0 && (
          <FilterRow label="标签">
            <FilterPill
              active={tagIds.length === 0}
              onClick={() => onPatch({ tagIds: null, page: null })}
            >
              全部
            </FilterPill>
            {visibleTags.map((tag) => (
              <FilterPill
                key={tag.id}
                active={tagIds.includes(tag.id)}
                onClick={() => toggleTag(tag.id)}
              >
                {tag.name}
              </FilterPill>
            ))}
            {tags.length > INITIAL_TAG_VISIBLE && (
              <button
                type="button"
                onClick={() => setTagsExpanded((prev) => !prev)}
                className="inline-flex items-center gap-0.5 rounded-full px-2.5 py-1 text-xs text-muted-foreground transition-colors hover:text-foreground"
              >
                {tagsExpanded ? (
                  <>
                    收起
                    <ChevronUp className="size-3.5" />
                  </>
                ) : (
                  <>
                    更多 ({tags.length - INITIAL_TAG_VISIBLE})
                    <ChevronDown className="size-3.5" />
                  </>
                )}
              </button>
            )}
          </FilterRow>
        )}
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/55 pt-3.5">
        <div className="inline-flex flex-wrap items-center rounded-full border border-border/70 bg-background/50 p-1">
          {sortOptions.map((item) => {
            const active = sort === item;
            return (
              <button
                key={item}
                type="button"
                onClick={() => onPatch({ sort: item, page: null })}
                className={cn(
                  "relative rounded-full px-3 py-1 text-xs font-medium transition-colors",
                  active
                    ? "text-primary-foreground"
                    : "text-muted-foreground hover:text-foreground",
                )}
              >
                {active && (
                  <motion.span
                    layoutId="catalog-sort-pill"
                    transition={{ type: "spring", stiffness: 420, damping: 32 }}
                    className="absolute inset-0 rounded-full bg-primary"
                  />
                )}
                <span className="relative z-10">
                  {ANIME_SEARCH_SORT_LABELS[item]}
                </span>
              </button>
            );
          })}
        </div>

        {hasFilters && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            className="h-8 rounded-full text-xs text-muted-foreground hover:text-foreground"
            onClick={onReset}
          >
            <RotateCcw className="mr-1.5 size-3.5" />
            重置筛选
          </Button>
        )}
      </div>
    </section>
  );
}
