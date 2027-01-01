import { useQuery } from "@tanstack/react-query";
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
import { Check, ChevronsUpDown, Hash, Loader2, X } from "lucide-react";
import { type ReactNode, useEffect, useState } from "react";

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;
const SEARCH_DEBOUNCE_MS = 250;

export interface AsyncEntityComboboxProps<T extends { id: string }> {
  value?: string;
  onChange: (id: string | null) => void;
  queryKeyPrefix: string;
  searchEntities: (keyword: string) => Promise<T[]>;
  fetchEntityLabel: (id: string) => Promise<string>;
  getEntityLabel: (item: T) => string;
  renderOption: (item: T) => ReactNode;
  icon: ReactNode;
  placeholder: string;
  searchPlaceholder: string;
  emptyText: string;
  groupHeading: string;
  fallbackPrefix: string;
  clearAriaLabel: string;
  disabled?: boolean;
  className?: string;
}

/** 管理端跨模块泛型异步搜索选择器（支持名称检索与粘贴正整数 ID 直达） */
export function AsyncEntityCombobox<T extends { id: string }>({
  value,
  onChange,
  queryKeyPrefix,
  searchEntities,
  fetchEntityLabel,
  getEntityLabel,
  renderOption,
  icon,
  placeholder,
  searchPlaceholder,
  emptyText,
  groupHeading,
  fallbackPrefix,
  clearAriaLabel,
  disabled = false,
  className,
}: AsyncEntityComboboxProps<T>) {
  const [open, setOpen] = useState(false);
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [cachedLabel, setCachedLabel] = useState<{
    id: string;
    label: string;
  } | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedSearch(search.trim());
    }, SEARCH_DEBOUNCE_MS);
    return () => window.clearTimeout(timer);
  }, [search]);

  const localLabel =
    value && cachedLabel?.id === value ? cachedLabel.label : null;

  const detailQuery = useQuery({
    queryKey: ["admin", queryKeyPrefix, "combobox-label", value],
    queryFn: () => fetchEntityLabel(value as string),
    enabled: Boolean(value && !localLabel),
    staleTime: 5 * 60_000,
    retry: false,
  });

  const listQuery = useQuery({
    queryKey: ["admin", queryKeyPrefix, "combobox-search", debouncedSearch],
    queryFn: () => searchEntities(debouncedSearch),
    enabled: open,
    staleTime: 30_000,
  });

  const items = listQuery.data ?? [];
  const trimmedSearch = search.trim();
  const isDebouncing = trimmedSearch !== debouncedSearch;
  const isSearching = isDebouncing || listQuery.isFetching;
  const visibleItems = isDebouncing ? [] : items;
  const canUseDirectId =
    POSITIVE_ID_PATTERN.test(trimmedSearch) &&
    !visibleItems.some((item) => item.id === trimmedSearch);

  const displayLabel = value
    ? localLabel || detailQuery.data || `${fallbackPrefix} #${value}`
    : null;

  const handleSelect = (id: string, label?: string) => {
    if (label) setCachedLabel({ id, label });
    onChange(id);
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
              {icon}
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
              placeholder={searchPlaceholder}
            />
            <CommandList>
              {isSearching && (
                <div className="flex items-center justify-center gap-2 py-4 text-xs text-muted-foreground">
                  <Loader2 className="size-3.5 animate-spin" />
                  搜索中...
                </div>
              )}

              {!isSearching && visibleItems.length === 0 && !canUseDirectId && (
                <CommandEmpty>{emptyText}</CommandEmpty>
              )}

              {canUseDirectId && (
                <CommandGroup heading="按 ID 定位">
                  <CommandItem
                    value={`direct-${trimmedSearch}`}
                    onSelect={() => handleSelect(trimmedSearch)}
                  >
                    <Hash className="size-3.5 text-muted-foreground" />
                    <span className="font-mono text-xs">
                      直接筛选{fallbackPrefix} #{trimmedSearch}
                    </span>
                  </CommandItem>
                </CommandGroup>
              )}

              {visibleItems.length > 0 && (
                <CommandGroup heading={groupHeading}>
                  {visibleItems.map((item) => {
                    const selected = value === item.id;
                    return (
                      <CommandItem
                        key={item.id}
                        value={item.id}
                        onSelect={() =>
                          handleSelect(item.id, getEntityLabel(item))
                        }
                        className="flex items-center gap-2 py-2"
                      >
                        <Check
                          className={cn(
                            "size-3.5 shrink-0 text-primary transition-opacity",
                            selected ? "opacity-100" : "opacity-0",
                          )}
                        />
                        {renderOption(item)}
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
          aria-label={clearAriaLabel}
          className="size-9 shrink-0 text-muted-foreground hover:text-foreground"
          onClick={() => onChange(null)}
        >
          <X className="size-3.5" />
        </Button>
      )}
    </div>
  );
}
