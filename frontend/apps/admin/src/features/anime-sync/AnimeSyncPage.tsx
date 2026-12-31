import { useQuery } from "@tanstack/react-query";
import {
  type ExternalAnimeCandidate,
  MAX_EXTERNAL_SEARCH_PAGE,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import { CalendarDays, Download, RefreshCw, Search, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useCallback, useMemo, useState } from "react";
import { useSearchParams } from "react-router";
import {
  adminQueryClient,
  publicCategoryApi,
  useAdminAuth,
} from "@/lib/client";
import { BatchImportDialog } from "./components/BatchImportDialog";
import { ExternalAnimePreviewSheet } from "./components/ExternalAnimePreviewSheet";
import { ExternalCalendarPanel } from "./components/ExternalCalendarPanel";
import { ExternalSearchPanel } from "./components/ExternalSearchPanel";

type SyncViewTab = "search" | "calendar";

const VIEW_TABS: ReadonlyArray<{
  id: SyncViewTab;
  label: string;
  icon: typeof Search;
}> = [
  { id: "search", label: "搜索", icon: Search },
  { id: "calendar", label: "当季放送表", icon: CalendarDays },
];

function parseSearchPage(raw: string | null): number {
  if (!raw) return 1;
  const parsed = Number.parseInt(raw, 10);
  if (!Number.isFinite(parsed) || parsed <= 1) return 1;
  return Math.min(parsed, MAX_EXTERNAL_SEARCH_PAGE);
}

/** 管理端外源同步中心：按会话纪元重挂载，切换账号时自动清理勾选与在途弹窗 */
export function AnimeSyncPage() {
  const sessionEpoch = useAdminAuth((state) => state.sessionEpoch);
  return <AnimeSyncContent key={sessionEpoch} />;
}

function AnimeSyncContent() {
  const [searchParams, setSearchParams] = useSearchParams();
  const activeTab: SyncViewTab =
    searchParams.get("tab") === "calendar" ? "calendar" : "search";
  const keyword = searchParams.get("keyword")?.trim() ?? "";
  const page = parseSearchPage(searchParams.get("page"));

  const [previewExternalId, setPreviewExternalId] = useState<string | null>(
    null,
  );
  const [selectedMap, setSelectedMap] = useState<
    Map<string, ExternalAnimeCandidate>
  >(() => new Map());
  const [batchOpen, setBatchOpen] = useState(false);
  const [batchSnapshot, setBatchSnapshot] = useState<ExternalAnimeCandidate[]>(
    [],
  );

  const categoriesQuery = useQuery({
    queryKey: ["public", "categories"],
    queryFn: () => publicCategoryApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const selectedIds = useMemo(() => new Set(selectedMap.keys()), [selectedMap]);
  const selectedItems = useMemo(
    () => Array.from(selectedMap.values()),
    [selectedMap],
  );

  const handleTabChange = (nextTab: SyncViewTab) => {
    const next = new URLSearchParams(searchParams);
    if (nextTab === "search") next.delete("tab");
    else next.set("tab", nextTab);
    setSearchParams(next);
  };

  const handleSearchChange = (nextKeyword: string, nextPage: number) => {
    const next = new URLSearchParams(searchParams);
    if (nextKeyword) next.set("keyword", nextKeyword);
    else next.delete("keyword");
    const clampedPage = Math.min(
      Math.max(1, nextPage),
      MAX_EXTERNAL_SEARCH_PAGE,
    );
    if (clampedPage <= 1) next.delete("page");
    else next.set("page", String(clampedPage));
    setSearchParams(next);
  };

  const handleToggleSelect = useCallback((item: ExternalAnimeCandidate) => {
    if (item.imported) return;
    setSelectedMap((prev) => {
      const next = new Map(prev);
      if (next.has(item.externalId)) {
        next.delete(item.externalId);
      } else {
        next.set(item.externalId, item);
      }
      return next;
    });
  }, []);

  const handleBatchSelect = useCallback(
    (items: ExternalAnimeCandidate[], selected: boolean) => {
      setSelectedMap((prev) => {
        const next = new Map(prev);
        for (const item of items) {
          if (item.imported) continue;
          if (selected) next.set(item.externalId, item);
          else next.delete(item.externalId);
        }
        return next;
      });
    },
    [],
  );

  const handleRemoveSelected = useCallback((externalIds: string[]) => {
    if (externalIds.length === 0) return;
    setSelectedMap((prev) => {
      let changed = false;
      const next = new Map(prev);
      for (const id of externalIds) {
        if (next.delete(id)) changed = true;
      }
      return changed ? next : prev;
    });
  }, []);

  const handleOpenBatch = () => {
    if (selectedItems.length === 0) return;
    setBatchSnapshot(selectedItems);
    setBatchOpen(true);
  };

  const handleRefresh = () => {
    void adminQueryClient.invalidateQueries({
      queryKey: [
        "admin",
        "anime-sync",
        activeTab === "calendar" ? "calendar" : "search",
      ],
    });
  };

  return (
    <div className="space-y-5 pb-16">
      <motion.div
        initial={{ opacity: 0, y: 8 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.24, ease: [0.22, 1, 0.36, 1] }}
        className="flex flex-wrap items-start justify-between gap-4"
      >
        <div className="space-y-1">
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            外源同步
          </h1>
          <p className="text-sm text-muted-foreground">
            从 Bangumi 检索、预览并导入番剧
          </p>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={handleRefresh}
        >
          <RefreshCw className="mr-1.5 size-3.5" />
          刷新
        </Button>
      </motion.div>

      <div
        role="tablist"
        aria-label="外源同步视图"
        className="yozora-surface inline-flex items-center gap-1 rounded-2xl p-1"
      >
        {VIEW_TABS.map(({ id, label, icon: Icon }) => {
          const active = activeTab === id;
          return (
            <button
              key={id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => handleTabChange(id)}
              className={cn(
                "relative flex items-center gap-1.5 rounded-xl px-4 py-2 text-sm font-medium transition-colors",
                active
                  ? "text-foreground"
                  : "text-muted-foreground hover:text-foreground",
              )}
            >
              {active && (
                <motion.span
                  layoutId="anime-sync-tab-pill"
                  transition={{ type: "spring", stiffness: 460, damping: 36 }}
                  className="absolute inset-0 rounded-xl bg-background shadow-xs ring-1 ring-border/70"
                />
              )}
              <Icon
                className={cn("relative size-4", active && "text-primary")}
              />
              <span className="relative">{label}</span>
            </button>
          );
        })}
      </div>

      <AnimatePresence mode="wait">
        <motion.div
          key={activeTab}
          initial={{ opacity: 0, y: 8 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -6 }}
          transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
        >
          {activeTab === "search" ? (
            <ExternalSearchPanel
              keyword={keyword}
              page={page}
              selectedIds={selectedIds}
              onSearchChange={handleSearchChange}
              onToggleSelect={handleToggleSelect}
              onBatchSelect={handleBatchSelect}
              onPreview={setPreviewExternalId}
            />
          ) : (
            <ExternalCalendarPanel
              selectedIds={selectedIds}
              onToggleSelect={handleToggleSelect}
              onBatchSelect={handleBatchSelect}
              onPreview={setPreviewExternalId}
            />
          )}
        </motion.div>
      </AnimatePresence>

      <AnimatePresence>
        {selectedItems.length > 0 && (
          <motion.div
            initial={{ opacity: 0, y: 20, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 16, scale: 0.96 }}
            transition={{ type: "spring", stiffness: 420, damping: 32 }}
            className="fixed right-6 bottom-6 left-6 z-40 mx-auto flex max-w-md items-center justify-between gap-3 rounded-2xl px-4 py-3 yozora-liquid-glass"
          >
            <div className="flex items-center gap-2 text-sm">
              <span className="font-medium tabular-nums">
                已选 {selectedItems.length} 部
              </span>
              <Button
                type="button"
                variant="ghost"
                size="sm"
                className="h-7 px-2 text-xs text-muted-foreground"
                onClick={() => setSelectedMap(new Map())}
              >
                <X className="mr-1 size-3" />
                清空
              </Button>
            </div>
            <Button type="button" size="sm" onClick={handleOpenBatch}>
              <Download className="mr-1.5 size-3.5" />
              批量导入
            </Button>
          </motion.div>
        )}
      </AnimatePresence>

      <ExternalAnimePreviewSheet
        externalId={previewExternalId}
        categories={categoriesQuery.data ?? []}
        onClose={() => setPreviewExternalId(null)}
        onImported={(result) => handleRemoveSelected([result.externalId])}
      />

      <BatchImportDialog
        open={batchOpen}
        items={batchSnapshot}
        categories={categoriesQuery.data ?? []}
        onOpenChange={setBatchOpen}
        onImportedIds={handleRemoveSelected}
      />
    </div>
  );
}
