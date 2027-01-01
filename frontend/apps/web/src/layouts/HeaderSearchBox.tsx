import { useQuery } from "@tanstack/react-query";
import { cn } from "@yozora/ui/lib/utils";
import { ArrowRight, Loader2, Search, Tv, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import {
  type FormEvent,
  type KeyboardEvent as ReactKeyboardEvent,
  useEffect,
  useRef,
  useState,
} from "react";
import { useLocation, useNavigate } from "react-router";
import { webSearchApi } from "@/lib/client";

const SUGGESTION_DEBOUNCE_MS = 220;

/** 顶栏液态玻璃实时联想搜索框（支持 / 快捷键、防抖联想与键盘导航） */
export function HeaderSearchBox() {
  const navigate = useNavigate();
  const location = useLocation();
  const [keyword, setKeyword] = useState("");
  const [debounced, setDebounced] = useState("");
  const [focused, setFocused] = useState(false);
  const [activeIndex, setActiveIndex] = useState(-1);
  const containerRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);

  // 在目录页通过 URL 切换关键词时同步回显，离开后保持当前输入
  useEffect(() => {
    if (location.pathname !== "/animes") return;
    const param = new URLSearchParams(location.search).get("keyword") ?? "";
    setKeyword(param);
  }, [location.pathname, location.search]);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebounced(keyword.trim());
    }, SUGGESTION_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [keyword]);

  // 全局 / 快捷键聚焦搜索框
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== "/" || event.metaKey || event.ctrlKey || event.altKey) {
        return;
      }
      const target = event.target as HTMLElement | null;
      if (
        target?.tagName === "INPUT" ||
        target?.tagName === "TEXTAREA" ||
        target?.isContentEditable
      ) {
        return;
      }
      event.preventDefault();
      inputRef.current?.focus();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, []);

  // 点击外部关闭联想浮层
  useEffect(() => {
    if (!focused) return;
    const onPointerDown = (event: PointerEvent) => {
      if (!containerRef.current?.contains(event.target as Node)) {
        setFocused(false);
      }
    };
    window.addEventListener("pointerdown", onPointerDown);
    return () => window.removeEventListener("pointerdown", onPointerDown);
  }, [focused]);

  const trimmed = keyword.trim();
  const isDebouncing = trimmed !== debounced;
  const shouldFetch = focused && debounced.length > 0;

  const suggestionsQuery = useQuery({
    queryKey: ["web", "search", "suggestions", debounced],
    queryFn: () => webSearchApi.suggestAnimes(debounced, 8),
    enabled: shouldFetch,
    staleTime: 60_000,
    retry: false,
  });

  const visibleItems =
    isDebouncing || suggestionsQuery.isError
      ? []
      : (suggestionsQuery.data ?? []);
  const isLoading = isDebouncing || suggestionsQuery.isFetching;
  const dropdownOpen = focused && trimmed.length > 0;

  const submitSearch = (text: string) => {
    const cleaned = text.trim();
    setFocused(false);
    inputRef.current?.blur();
    navigate(
      cleaned ? `/animes?keyword=${encodeURIComponent(cleaned)}` : "/animes",
    );
  };

  const openAnime = (animeId: string) => {
    setFocused(false);
    inputRef.current?.blur();
    navigate(`/animes/${animeId}`);
  };

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    submitSearch(keyword);
  };

  const handleKeyDown = (event: ReactKeyboardEvent<HTMLInputElement>) => {
    if (event.nativeEvent.isComposing || event.keyCode === 229) return;
    if (event.key === "Escape") {
      setFocused(false);
      inputRef.current?.blur();
      return;
    }
    if (!dropdownOpen || visibleItems.length === 0) return;

    if (event.key === "ArrowDown") {
      event.preventDefault();
      setActiveIndex((prev) => (prev + 1) % visibleItems.length);
    } else if (event.key === "ArrowUp") {
      event.preventDefault();
      setActiveIndex((prev) =>
        prev <= 0 ? visibleItems.length - 1 : prev - 1,
      );
    } else if (event.key === "Enter" && activeIndex >= 0) {
      const selected = visibleItems[activeIndex];
      if (selected) {
        event.preventDefault();
        openAnime(selected.id);
      }
    }
  };

  return (
    <div
      ref={containerRef}
      className="relative mx-auto hidden max-w-lg flex-1 md:block"
    >
      <form onSubmit={handleSubmit}>
        <div className="yozora-liquid-glass yozora-liquid-glass-interactive group relative flex h-10 w-full items-center rounded-full px-4">
          <Search className="mr-2.5 size-4 shrink-0 text-muted-foreground transition-colors group-focus-within:text-primary" />
          <input
            ref={inputRef}
            type="search"
            role="combobox"
            value={keyword}
            maxLength={60}
            onFocus={() => {
              setFocused(true);
              setActiveIndex(-1);
            }}
            onChange={(event) => {
              setKeyword(event.target.value);
              setActiveIndex(-1);
            }}
            onKeyDown={handleKeyDown}
            placeholder="搜索番剧"
            aria-label="搜索番剧"
            aria-expanded={dropdownOpen}
            aria-autocomplete="list"
            className="h-full w-full bg-transparent text-sm text-foreground placeholder:text-muted-foreground/75 focus:outline-none [&::-webkit-search-cancel-button]:hidden"
          />
          {keyword ? (
            <div className="ml-2 flex shrink-0 items-center gap-1">
              <button
                type="button"
                aria-label="清空搜索"
                onClick={() => {
                  setKeyword("");
                  inputRef.current?.focus();
                }}
                className="flex size-6 items-center justify-center rounded-full text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground"
              >
                <X className="size-3.5" />
              </button>
              <button
                type="submit"
                aria-label="提交搜索"
                className="flex size-7 items-center justify-center rounded-full bg-primary text-primary-foreground transition-transform hover:scale-105"
              >
                <ArrowRight className="size-3.5" />
              </button>
            </div>
          ) : (
            <kbd className="pointer-events-none ml-2.5 hidden h-5 min-w-5 shrink-0 items-center justify-center rounded border border-foreground/12 bg-foreground/5 px-1.5 font-mono text-[11px] text-muted-foreground/75 sm:inline-flex">
              /
            </kbd>
          )}
        </div>
      </form>

      <AnimatePresence>
        {dropdownOpen && (
          <motion.div
            initial={{ opacity: 0, y: 6, scale: 0.985 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: 4, scale: 0.985 }}
            transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
            className="yozora-toast-glass absolute top-full right-0 left-0 z-50 mt-2 overflow-hidden rounded-2xl p-1.5"
          >
            {isLoading ? (
              <div className="flex items-center justify-center gap-2 py-6 text-xs text-muted-foreground">
                <Loader2 className="size-3.5 animate-spin" />
                正在联想...
              </div>
            ) : visibleItems.length > 0 ? (
              <div className="max-h-96 overflow-y-auto">
                {visibleItems.map((item, idx) => (
                  <button
                    key={item.id}
                    type="button"
                    onMouseDown={(event) => event.preventDefault()}
                    onClick={() => openAnime(item.id)}
                    className={cn(
                      "flex w-full items-center gap-3 rounded-xl px-2.5 py-2 text-left transition-colors",
                      activeIndex === idx
                        ? "bg-primary/14 text-foreground"
                        : "hover:bg-foreground/6",
                    )}
                  >
                    {item.coverUrl ? (
                      <img
                        src={item.coverUrl}
                        alt={item.title}
                        className="h-12 w-9 shrink-0 rounded-lg object-cover ring-1 ring-border/50"
                      />
                    ) : (
                      <div className="flex h-12 w-9 shrink-0 items-center justify-center rounded-lg bg-muted/60 text-muted-foreground">
                        <Tv className="size-4" />
                      </div>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-medium text-foreground">
                        {item.title}
                      </p>
                      <p className="mt-0.5 truncate text-xs text-muted-foreground">
                        {[
                          item.originalTitle,
                          item.releaseYear ? String(item.releaseYear) : null,
                          item.categoryName,
                        ]
                          .filter(Boolean)
                          .join(" · ")}
                      </p>
                    </div>
                    {item.averageScore !== null && (
                      <span className="shrink-0 font-mono text-xs font-semibold text-amber-500 dark:text-amber-300">
                        {item.averageScore.toFixed(1)}
                      </span>
                    )}
                  </button>
                ))}
              </div>
            ) : (
              <p className="py-5 text-center text-xs text-muted-foreground">
                暂无直接匹配，回车查看全部结果
              </p>
            )}

            <div className="mt-1 border-t border-border/50 pt-1">
              <button
                type="button"
                onMouseDown={(event) => event.preventDefault()}
                onClick={() => submitSearch(trimmed)}
                className="flex w-full items-center justify-between rounded-xl px-3 py-2 text-xs font-medium text-muted-foreground transition-colors hover:bg-foreground/6 hover:text-primary"
              >
                <span className="truncate">查看 “{trimmed}” 全部搜索结果</span>
                <ArrowRight className="ml-2 size-3.5 shrink-0" />
              </button>
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
