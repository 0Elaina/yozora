import { useQuery } from "@tanstack/react-query";
import { PUBLISH_STATUS_LABELS } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Command,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from "@yozora/ui/components/command";
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@yozora/ui/components/popover";
import { cn } from "@yozora/ui/lib/utils";
import { Check, ChevronsUpDown, Hash, Loader2, Tv, X } from "lucide-react";
import { useEffect, useState } from "react";
import { adminAnimeApi } from "@/lib/client";

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;
const SEARCH_DEBOUNCE_MS = 250;

export interface AnimeComboboxProps {
  value?: string;
  selectedLabel?: string | null;
  onChange: (animeId: string | null, label?: string | null) => void;
  placeholder?: string;
  disabled?: boolean;
  className?: string;
}

/** 管理端跨模块番剧异步搜索选择器（支持关键词检索与直接按 ID 定位） */
export function AnimeCombobox({
  value,
  selectedLabel,
  onChange,
  placeholder = "按番剧筛选",
  disabled = false,
  className,
}: AnimeComboboxProps) {
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [cachedLabel, setCachedLabel] = useState<{
    id: string;
    title: string;
  } | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(search.trim());
    }, SEARCH_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [search]);

  const knownLabel =
    selectedLabel ||
    (value && cachedLabel?.id === value ? cachedLabel.title : null);

  const detailQuery = useQuery({
    queryKey: ["admin", "animes", "combobox-label", value],
    queryFn: () => adminAnimeApi.getAnimeDetail(value as string),
    enabled: Boolean(value && !knownLabel),
    staleTime: 5 * 60_000,
    retry: false,
  });

  const listQuery = useQuery({
    queryKey: ["admin", "animes", "combobox-search", debouncedSearch],
    queryFn: () =>
      adminAnimeApi.pageAnimes({
        page: 1,
        size: 12,
        keyword: debouncedSearch || undefined,
      }),
    enabled: open,
    staleTime: 30_000,
  });

  const items = listQuery.data?.items ?? [];
  const trimmedSearch = search.trim();
  const canUseDirectId =
    POSITIVE_ID_PATTERN.test(trimmedSearch) &&
    !items.some((item) => item.id === trimmedSearch);

  const displayLabel = value
    ? knownLabel || detailQuery.data?.title || `番剧 #${value}`
    : null;

  const handleSelect = (animeId: string, title?: string | null) => {
    if (title) {
      setCachedLabel({ id: animeId, title });
    }
    onChange(animeId, title ?? null);
    setOpen(false);
  };

  return (
    <div className={cn("flex items-center gap-1", className)}>
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger asChild>
          <Button
            type="button"
            variant="outline"
            role="combobox"
            aria-expanded={open}
            disabled={disabled}
            className={cn(
              "h-9 min-w-0 flex-1 justify-between gap-2 px-3 font-normal",
              !displayLabel && "text-muted-foreground",
            )}
          >
            <span className="flex min-w-0 items-center gap-2">
              <Tv className="size-3.5 shrink-0 text-muted-foreground" />
              <span className="truncate text-sm">
                {displayLabel ?? placeholder}
              </span>
            </span>
            <ChevronsUpDown className="size-3.5 shrink-0 opacity-50" />
          </Button>
        </PopoverTrigger>

        <PopoverContent align="start" className="w-80 p-0">
          <Command shouldFilter={false}>
            <CommandInput
              value={search}
              onValueChange={setSearch}
              placeholder="搜索番剧名称或粘贴番剧 ID..."
            />
            <CommandList>
              {listQuery.isFetching && (
                <div className="flex items-center justify-center gap-2 py-4 text-xs text-muted-foreground">
                  <Loader2 className="size-3.5 animate-spin" />
                  搜索中...
                </div>
              )}

              {!listQuery.isFetching &&
                items.length === 0 &&
                !canUseDirectId && (
                  <CommandEmpty>未找到匹配的番剧</CommandEmpty>
                )}

              {canUseDirectId && (
                <CommandGroup heading="按 ID 定位">
                  <CommandItem
                    value={`direct-${trimmedSearch}`}
                    onSelect={() => handleSelect(trimmedSearch)}
                  >
                    <Hash className="size-3.5 text-muted-foreground" />
                    <span className="font-mono text-xs">
                      直接筛选番剧 #{trimmedSearch}
                    </span>
                  </CommandItem>
                </CommandGroup>
              )}

              {items.length > 0 && (
                <CommandGroup heading="番剧列表">
                  {items.map((anime) => {
                    const selected = value === anime.id;
                    return (
                      <CommandItem
                        key={anime.id}
                        value={anime.id}
                        onSelect={() => handleSelect(anime.id, anime.title)}
                        className="flex items-center justify-between gap-2 py-2"
                      >
                        <div className="flex min-w-0 items-center gap-2">
                          <Check
                            className={cn(
                              "size-3.5 shrink-0 text-primary transition-opacity",
                              selected ? "opacity-100" : "opacity-0",
                            )}
                          />
                          <div className="min-w-0">
                            <p className="truncate text-sm font-medium">
                              {anime.title}
                            </p>
                            <p className="truncate font-mono text-[11px] text-muted-foreground">
                              #{anime.id}
                              {anime.releaseYear
                                ? ` · ${anime.releaseYear}`
                                : ""}
                            </p>
                          </div>
                        </div>
                        <Badge
                          variant="secondary"
                          className="shrink-0 text-[10px]"
                        >
                          {PUBLISH_STATUS_LABELS[anime.publishStatus]}
                        </Badge>
                      </CommandItem>
                    );
                  })}
                </CommandGroup>
              )}
            </CommandList>
          </Command>
        </PopoverContent>
      </Popover>

      {value && (
        <Button
          type="button"
          variant="ghost"
          size="icon"
          disabled={disabled}
          aria-label="清除番剧筛选"
          className="size-9 shrink-0 text-muted-foreground hover:text-foreground"
          onClick={() => onChange(null, null)}
        >
          <X className="size-3.5" />
        </Button>
      )}
    </div>
  );
}
