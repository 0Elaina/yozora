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
import {
  ChevronDown,
  ChevronUp,
  RotateCcw,
  SlidersHorizontal,
  X,
} from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { toast } from "sonner";
import { YOZORA_EASE, YOZORA_TAB_SPRING } from "@/components/MotionPrimitives";

const ALL_VALUE = "__ALL__";
const CURRENT_YEAR = new Date().getFullYear();
const YEAR_OPTIONS = Array.from(
  { length: 30 },
  (_, idx) => CURRENT_YEAR + 1 - idx,
);
const INITIAL_TAG_VISIBLE = 12;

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
      <span className="w-10 shrink-0 pt-1 text-xs font-medium text-muted-foreground">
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

/** 番剧目录极简液态玻璃筛选栏（首屏仅留分类与排序，更多条件平滑折叠展开） */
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
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [tagsExpanded, setTagsExpanded] = useState(false);

  const visibleTags = tagsExpanded ? tags : tags.slice(0, INITIAL_TAG_VISIBLE);
  const sortOptions: AnimeSearchSort[] = keyword
    ? ["RELEVANCE", "HOT", "SCORE", "LATEST", "NEWEST"]
    : ["HOT", "SCORE", "LATEST", "NEWEST"];

  const tagNameMap = new Map(tags.map((item) => [item.id, item.name]));
  const advancedFilterCount =
    (broadcastStatus ? 1 : 0) +
    (region ? 1 : 0) +
    (year ? 1 : 0) +
    (season ? 1 : 0) +
    tagIds.length;

  const activeSummaryChips: Array<{
    key: string;
    label: string;
    onRemove: () => void;
  }> = [
    ...(broadcastStatus
      ? [
          {
            key: `status-${broadcastStatus}`,
            label: BROADCAST_STATUS_LABELS[broadcastStatus],
            onRemove: () => onPatch({ broadcastStatus: null, page: null }),
          },
        ]
      : []),
    ...(region
      ? [
          {
            key: `region-${region}`,
            label: ANIME_REGION_LABELS[region],
            onRemove: () => onPatch({ region: null, page: null }),
          },
        ]
      : []),
    ...(year
      ? [
          {
            key: `year-${year}`,
            label: `${year} 年`,
            onRemove: () => onPatch({ year: null, page: null }),
          },
        ]
      : []),
    ...(season
      ? [
          {
            key: `season-${season}`,
            label: ANIME_SEASON_LABELS[season],
            onRemove: () => onPatch({ season: null, page: null }),
          },
        ]
      : []),
    ...tagIds.map((id) => ({
      key: `tag-${id}`,
      label: tagNameMap.get(id) ?? `标签 #${id}`,
      onRemove: () =>
        onPatch({
          tagIds: tagIds.filter((item) => item !== id),
          page: null,
        }),
    })),
  ];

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
    <section className="space-y-3">
      {/* 精简单行液态玻璃主工具条：分类 + 排序 + 更多筛选入口 */}
      <div className="yozora-liquid-glass flex flex-wrap items-center justify-between gap-3 rounded-2xl px-4 py-3">
        <div className="flex min-w-0 flex-wrap items-center gap-1.5">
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
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="inline-flex flex-wrap items-center rounded-full bg-foreground/[0.05] p-1 dark:bg-white/[0.06]">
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
                      transition={YOZORA_TAB_SPRING}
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

          <Button
            type="button"
            size="sm"
            variant={
              drawerOpen || advancedFilterCount > 0 ? "secondary" : "outline"
            }
            onClick={() => setDrawerOpen((prev) => !prev)}
            className={cn(
              "h-8 gap-1.5 rounded-full px-3.5 text-xs",
              advancedFilterCount > 0 &&
                "border border-primary/35 bg-primary/14 text-primary hover:bg-primary/20",
            )}
          >
            <SlidersHorizontal className="size-3.5" />
            <span>筛选</span>
            {advancedFilterCount > 0 && (
              <span className="font-mono text-[11px]">
                {advancedFilterCount}
              </span>
            )}
          </Button>

          {hasFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-8 rounded-full px-2.5 text-xs text-muted-foreground hover:text-foreground"
              onClick={onReset}
            >
              <RotateCcw className="mr-1 size-3.5" />
              重置
            </Button>
          )}
        </div>
      </div>

      {/* 抽屉收起时展示已选高级条件的极简芯片，支持一键移除 */}
      {!drawerOpen && activeSummaryChips.length > 0 && (
        <div className="flex flex-wrap items-center gap-1.5 px-1">
          {activeSummaryChips.map((chip) => (
            <button
              key={chip.key}
              type="button"
              onClick={chip.onRemove}
              className="inline-flex items-center gap-1 rounded-full border border-primary/30 bg-primary/12 px-2.5 py-0.5 text-xs text-primary transition-colors hover:bg-primary/20"
            >
              <span>{chip.label}</span>
              <X className="size-3" />
            </button>
          ))}
        </div>
      )}

      {/* 折叠式高级筛选面板（状态 / 地区 / 时间 / 标签） */}
      <AnimatePresence initial={false}>
        {drawerOpen && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.24, ease: YOZORA_EASE }}
            className="overflow-hidden"
          >
            <div className="yozora-liquid-glass space-y-3.5 rounded-2xl p-5">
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
                    onPatch({
                      year: value === ALL_VALUE ? null : value,
                      page: null,
                    })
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
          </motion.div>
        )}
      </AnimatePresence>
    </section>
  );
}
