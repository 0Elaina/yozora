import { useQuery } from "@tanstack/react-query";
import {
  ANIME_REGIONS,
  ANIME_SEARCH_SORTS,
  ANIME_SEARCH_TAG_MAX,
  ANIME_SEASONS,
  type AnimeSearchSort,
  API_CODES,
  BROADCAST_STATUSES,
  getErrorMessage,
  isApiError,
  type PageResult,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { ChevronLeft, ChevronRight, Compass, Info, X } from "lucide-react";
import { useCallback, useMemo } from "react";
import { useSearchParams } from "react-router";
import {
  AnimeCard,
  type AnimeCardData,
  AnimeCardSkeleton,
} from "@/components/AnimeCard";
import {
  PageReveal,
  StaggerGrid,
  StaggerItem,
} from "@/components/MotionPrimitives";
import {
  webAnimeApi,
  webCategoryApi,
  webSearchApi,
  webTagApi,
} from "@/lib/client";
import { CatalogFilterPanel } from "./components/CatalogFilterPanel";

const PAGE_SIZE = 24;
const ES_MAX_RESULT_WINDOW = 10_000;
const ES_MAX_PAGES = Math.floor(ES_MAX_RESULT_WINDOW / PAGE_SIZE);
const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;

function parseEnum<T extends string>(
  raw: string | null,
  allowed: readonly T[],
): T | undefined {
  return raw && allowed.includes(raw as T) ? (raw as T) : undefined;
}

function parsePositiveId(raw: string | null): string | undefined {
  const trimmed = raw?.trim();
  return trimmed && POSITIVE_ID_PATTERN.test(trimmed) ? trimmed : undefined;
}

function parseYear(raw: string | null): number | undefined {
  if (!raw) return undefined;
  const parsed = Number.parseInt(raw, 10);
  return Number.isFinite(parsed) && parsed >= 1900 && parsed <= 2100
    ? parsed
    : undefined;
}

function parseTagIds(params: URLSearchParams): string[] {
  const rawValues = params
    .getAll("tagIds")
    .flatMap((item) => item.split(","))
    .map((item) => item.trim())
    .filter((item) => POSITIVE_ID_PATTERN.test(item));
  return Array.from(new Set(rawValues)).slice(0, ANIME_SEARCH_TAG_MAX);
}

interface CatalogQueryResult {
  pageResult: PageResult<AnimeCardData>;
  fallbackMode: boolean;
}

/** 用户端番剧目录与全文搜索页（主力走 ES，无词 503 自动回退 PG 目录） */
export function CatalogPage() {
  const [searchParams, setSearchParams] = useSearchParams();

  const keyword = searchParams.get("keyword")?.trim() ?? "";
  const categoryId = parsePositiveId(searchParams.get("categoryId"));
  const tagIds = useMemo(() => parseTagIds(searchParams), [searchParams]);
  const year = parseYear(searchParams.get("year"));
  const season = parseEnum(searchParams.get("season"), ANIME_SEASONS);
  const region = parseEnum(searchParams.get("region"), ANIME_REGIONS);
  const broadcastStatus = parseEnum(
    searchParams.get("broadcastStatus"),
    BROADCAST_STATUSES,
  );
  const rawSort = parseEnum(searchParams.get("sort"), ANIME_SEARCH_SORTS);
  const sort: AnimeSearchSort =
    rawSort && (keyword || rawSort !== "RELEVANCE")
      ? rawSort
      : keyword
        ? "RELEVANCE"
        : "HOT";
  const parsedPage = Number.parseInt(searchParams.get("page") ?? "1", 10);
  const page = Number.isFinite(parsedPage) && parsedPage > 0 ? parsedPage : 1;

  const patchParams = useCallback(
    (patch: Record<string, string | string[] | null | undefined>) => {
      const next = new URLSearchParams(searchParams);
      for (const [key, value] of Object.entries(patch)) {
        if (value === undefined) continue;
        next.delete(key);
        if (value === null) continue;
        if (Array.isArray(value)) {
          for (const item of value) {
            if (item) next.append(key, item);
          }
        } else if (value.trim()) {
          next.set(key, value.trim());
        }
      }
      setSearchParams(next);
    },
    [searchParams, setSearchParams],
  );

  const categoriesQuery = useQuery({
    queryKey: ["web", "categories"],
    queryFn: () => webCategoryApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const tagsQuery = useQuery({
    queryKey: ["web", "tags"],
    queryFn: () => webTagApi.listTags(),
    staleTime: 5 * 60_000,
  });

  const catalogQuery = useQuery({
    queryKey: [
      "web",
      "catalog",
      {
        keyword,
        categoryId,
        tagIds,
        year,
        season,
        region,
        broadcastStatus,
        sort,
        page,
      },
    ],
    queryFn: async (): Promise<CatalogQueryResult> => {
      try {
        const res = await webSearchApi.searchAnimes({
          page,
          size: PAGE_SIZE,
          keyword: keyword || undefined,
          categoryId,
          tagIds: tagIds.length > 0 ? tagIds : undefined,
          year,
          season,
          region,
          broadcastStatus,
          sort,
        });
        return { pageResult: res, fallbackMode: false };
      } catch (error) {
        if (
          !keyword &&
          isApiError(error) &&
          error.code === API_CODES.SEARCH_ENGINE_UNAVAILABLE
        ) {
          const fallback = await webAnimeApi.pageAnimes({
            page,
            size: PAGE_SIZE,
            categoryId,
            tagIds: tagIds.length > 0 ? tagIds : undefined,
            year,
            season,
            region,
            broadcastStatus,
            sort: sort === "NEWEST" ? "NEWEST" : "LATEST",
          });
          return { pageResult: fallback, fallbackMode: true };
        }
        throw error;
      }
    },
  });

  const pageResult = catalogQuery.isError
    ? undefined
    : catalogQuery.data?.pageResult;
  const items = pageResult?.items ?? [];
  const total = pageResult?.total ?? 0;
  const fallbackMode = Boolean(
    !catalogQuery.isError && catalogQuery.data?.fallbackMode,
  );
  const rawTotalPages = Math.max(1, Math.ceil(total / PAGE_SIZE));
  const totalPages = fallbackMode
    ? rawTotalPages
    : Math.min(rawTotalPages, ES_MAX_PAGES);

  const hasFilters = Boolean(
    keyword ||
      categoryId ||
      tagIds.length > 0 ||
      year ||
      season ||
      region ||
      broadcastStatus,
  );

  const handleReset = () => {
    setSearchParams(new URLSearchParams());
  };

  const handlePageChange = (nextPage: number) => {
    patchParams({ page: nextPage <= 1 ? null : String(nextPage) });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  return (
    <PageReveal className="space-y-6">
      <div className="flex flex-wrap items-baseline justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            {keyword ? `“${keyword}” 的搜索结果` : "番剧"}
          </h1>
          {!catalogQuery.isLoading && !catalogQuery.isError && (
            <span className="font-mono text-xs text-muted-foreground">
              共 {total} 部
            </span>
          )}
          {keyword && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 rounded-full px-2.5 text-xs text-muted-foreground"
              onClick={() =>
                patchParams({ keyword: null, sort: null, page: null })
              }
            >
              <X className="mr-1 size-3" />
              清除关键词
            </Button>
          )}
        </div>
      </div>

      <CatalogFilterPanel
        categories={categoriesQuery.data ?? []}
        tags={tagsQuery.data ?? []}
        keyword={keyword}
        categoryId={categoryId}
        tagIds={tagIds}
        year={year}
        season={season}
        region={region}
        broadcastStatus={broadcastStatus}
        sort={sort}
        hasFilters={hasFilters}
        onPatch={patchParams}
        onReset={handleReset}
      />

      {fallbackMode && (
        <div className="yozora-surface flex items-center gap-2 rounded-xl px-4 py-2.5 text-xs text-muted-foreground">
          <Info className="size-4 shrink-0 text-primary" />
          搜索服务暂不可用，当前以基础目录模式展示结果（按时间排序）
        </div>
      )}

      {catalogQuery.isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {Array.from({ length: 12 }, (_, idx) => `cat-sk-${idx}`).map((k) => (
            <AnimeCardSkeleton key={k} />
          ))}
        </div>
      ) : catalogQuery.isError ? (
        <StateView
          icon={<Compass className="size-5" />}
          title="加载失败"
          description={getErrorMessage(catalogQuery.error, "无法获取番剧列表")}
          action={
            <div className="flex flex-wrap items-center justify-center gap-2">
              {page > 1 && (
                <Button
                  type="button"
                  className="rounded-full"
                  onClick={() => handlePageChange(1)}
                >
                  返回第 1 页
                </Button>
              )}
              <Button
                type="button"
                variant="outline"
                className="rounded-full"
                onClick={() => void catalogQuery.refetch()}
              >
                重试
              </Button>
            </div>
          }
        />
      ) : items.length === 0 ? (
        <StateView
          icon={<Compass className="size-5" />}
          title="暂无匹配的番剧"
          description={hasFilters ? "尝试调整或清除部分筛选条件" : undefined}
          action={
            hasFilters ? (
              <Button
                type="button"
                variant="outline"
                className="rounded-full"
                onClick={handleReset}
              >
                重置筛选
              </Button>
            ) : undefined
          }
        />
      ) : (
        <>
          <StaggerGrid
            key={`${keyword}-${categoryId ?? ""}-${tagIds.join(",")}-${sort}-${page}`}
            className={
              catalogQuery.isFetching
                ? "grid grid-cols-2 gap-5 opacity-65 transition-opacity sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6"
                : "grid grid-cols-2 gap-5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6"
            }
          >
            {items.map((anime) => (
              <StaggerItem key={anime.id}>
                <AnimeCard anime={anime} />
              </StaggerItem>
            ))}
          </StaggerGrid>

          {totalPages > 1 && (
            <div className="flex items-center justify-center gap-3 pt-4">
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="rounded-full"
                disabled={page <= 1 || catalogQuery.isFetching}
                onClick={() => handlePageChange(page - 1)}
              >
                <ChevronLeft className="mr-1 size-4" />
                上一页
              </Button>
              <span className="font-mono text-xs text-muted-foreground">
                {page} / {totalPages}
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="rounded-full"
                disabled={page >= totalPages || catalogQuery.isFetching}
                onClick={() => handlePageChange(page + 1)}
              >
                下一页
                <ChevronRight className="ml-1 size-4" />
              </Button>
            </div>
          )}
        </>
      )}
    </PageReveal>
  );
}
