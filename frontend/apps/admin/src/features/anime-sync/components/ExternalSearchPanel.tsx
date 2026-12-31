import { useQuery } from "@tanstack/react-query";
import {
  type ExternalAnimeCandidate,
  getErrorMessage,
  MAX_EXTERNAL_SEARCH_PAGE,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import {
  CheckSquare,
  ChevronLeft,
  ChevronRight,
  Search,
  SearchX,
  Square,
  X,
} from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";
import { adminAnimeSyncApi } from "@/lib/client";
import { ExternalCandidateCard } from "./ExternalCandidateCard";

const PAGE_SIZE = 20;
const SKELETON_KEYS = ["s1", "s2", "s3", "s4", "s5", "s6"] as const;

export interface ExternalSearchPanelProps {
  keyword: string;
  page: number;
  selectedIds: ReadonlySet<string>;
  onSearchChange: (keyword: string, page: number) => void;
  onToggleSelect: (item: ExternalAnimeCandidate) => void;
  onBatchSelect: (items: ExternalAnimeCandidate[], selected: boolean) => void;
  onPreview: (externalId: string) => void;
}

/** Bangumi 关键词检索面板 */
export function ExternalSearchPanel({
  keyword,
  page,
  selectedIds,
  onSearchChange,
  onToggleSelect,
  onBatchSelect,
  onPreview,
}: ExternalSearchPanelProps) {
  const [input, setInput] = useState(keyword);

  useEffect(() => {
    setInput(keyword);
  }, [keyword]);

  const trimmedKeyword = keyword.trim();

  const searchQuery = useQuery({
    queryKey: [
      "admin",
      "anime-sync",
      "search",
      "BANGUMI",
      trimmedKeyword,
      page,
      PAGE_SIZE,
    ],
    queryFn: ({ signal }) =>
      adminAnimeSyncApi.search(
        { keyword: trimmedKeyword, page, size: PAGE_SIZE },
        signal,
      ),
    enabled: trimmedKeyword.length > 0,
    staleTime: 60_000,
  });

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    onSearchChange(input.trim(), 1);
  };

  const items = searchQuery.data?.items ?? [];
  const total = searchQuery.data?.total ?? 0;
  const currentPage = searchQuery.data?.page ?? page;
  const totalPages = Math.min(
    MAX_EXTERNAL_SEARCH_PAGE,
    Math.max(1, Math.ceil(total / PAGE_SIZE)),
  );
  const selectableItems = items.filter((item) => !item.imported);
  const allSelected =
    selectableItems.length > 0 &&
    selectableItems.every((item) => selectedIds.has(item.externalId));

  return (
    <div className="space-y-4">
      <form
        onSubmit={handleSubmit}
        className="yozora-surface flex flex-wrap items-center gap-2 rounded-2xl p-2.5"
      >
        <div className="relative min-w-52 flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={input}
            onChange={(event) => setInput(event.target.value)}
            placeholder="输入番剧名称或原名"
            maxLength={100}
            className="h-9 border-0 bg-transparent pl-9 pr-8 shadow-none focus-visible:ring-0"
          />
          {input && (
            <button
              type="button"
              aria-label="清空关键词"
              onClick={() => {
                setInput("");
                onSearchChange("", 1);
              }}
              className="absolute top-1/2 right-2.5 -translate-y-1/2 text-muted-foreground transition-colors hover:text-foreground"
            >
              <X className="size-3.5" />
            </button>
          )}
        </div>
        <Button type="submit" size="sm" disabled={!input.trim()}>
          搜索
        </Button>
      </form>

      {!trimmedKeyword && (
        <StateView
          icon={<Search className="size-5" />}
          title="检索 Bangumi 番剧"
          description="输入番剧名称或原名，预览元数据并导入为草稿"
        />
      )}

      {trimmedKeyword && searchQuery.isLoading && (
        <div className="grid gap-3.5 md:grid-cols-2">
          {SKELETON_KEYS.map((key) => (
            <Skeleton key={key} className="h-39 rounded-2xl" />
          ))}
        </div>
      )}

      {trimmedKeyword && searchQuery.isError && (
        <div className="yozora-surface flex items-center justify-between rounded-2xl p-5 text-sm text-muted-foreground">
          <span>{getErrorMessage(searchQuery.error, "搜索失败")}</span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => void searchQuery.refetch()}
          >
            重试
          </Button>
        </div>
      )}

      {trimmedKeyword && searchQuery.isSuccess && items.length === 0 && (
        <StateView
          icon={<SearchX className="size-5" />}
          title="未找到相关番剧"
          description="请换个关键词再试"
        />
      )}

      {trimmedKeyword && searchQuery.isSuccess && items.length > 0 && (
        <div className="space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
            <span className="tabular-nums">共 {total} 条结果</span>
            {selectableItems.length > 0 && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-7 px-2.5 text-xs"
                onClick={() => onBatchSelect(selectableItems, !allSelected)}
              >
                {allSelected ? (
                  <CheckSquare className="mr-1.5 size-3.5 text-primary" />
                ) : (
                  <Square className="mr-1.5 size-3.5" />
                )}
                {allSelected ? "取消全选本页" : "全选本页未导入"}
              </Button>
            )}
          </div>

          <div className="grid gap-3.5 md:grid-cols-2">
            {items.map((item, index) => (
              <ExternalCandidateCard
                key={item.externalId}
                item={item}
                index={index}
                selected={selectedIds.has(item.externalId)}
                onToggleSelect={onToggleSelect}
                onPreview={onPreview}
              />
            ))}
          </div>

          {totalPages > 1 && (
            <div className="flex items-center justify-between pt-2">
              <span className="text-xs text-muted-foreground tabular-nums">
                第 {currentPage} / {totalPages} 页
              </span>
              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={currentPage <= 1 || searchQuery.isFetching}
                  onClick={() =>
                    onSearchChange(trimmedKeyword, currentPage - 1)
                  }
                >
                  <ChevronLeft className="mr-1 size-4" />
                  上一页
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={currentPage >= totalPages || searchQuery.isFetching}
                  onClick={() =>
                    onSearchChange(trimmedKeyword, currentPage + 1)
                  }
                >
                  下一页
                  <ChevronRight className="ml-1 size-4" />
                </Button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
