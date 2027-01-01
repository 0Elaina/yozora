import { useQuery } from "@tanstack/react-query";
import { getAvatarFallback } from "@yozora/shared";
import {
  Avatar,
  AvatarFallback,
  AvatarImage,
} from "@yozora/ui/components/avatar";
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
import { Check, ChevronsUpDown, Hash, Loader2, User, X } from "lucide-react";
import { useEffect, useState } from "react";
import { adminUserApi } from "@/lib/client";

const POSITIVE_ID_PATTERN = /^[1-9]\d*$/;
const SEARCH_DEBOUNCE_MS = 250;

export interface UserComboboxProps {
  value?: string;
  selectedLabel?: string | null;
  onChange: (userId: string | null, label?: string | null) => void;
  placeholder?: string;
  disabled?: boolean;
  className?: string;
}

/** 管理端跨模块用户异步搜索选择器（支持昵称/用户名/邮箱检索与直接按 ID 定位） */
export function UserCombobox({
  value,
  selectedLabel,
  onChange,
  placeholder = "按用户筛选",
  disabled = false,
  className,
}: UserComboboxProps) {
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

  const knownLabel =
    selectedLabel ||
    (value && cachedLabel?.id === value ? cachedLabel.label : null);

  const detailQuery = useQuery({
    queryKey: ["admin", "users", "combobox-label", value],
    queryFn: () => adminUserApi.getUserDetail(value as string),
    enabled: Boolean(value && !knownLabel),
    staleTime: 5 * 60_000,
    retry: false,
  });

  const listQuery = useQuery({
    queryKey: ["admin", "users", "combobox-search", debouncedSearch],
    queryFn: () =>
      adminUserApi.pageUsers({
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
    ? knownLabel ||
      (detailQuery.data
        ? `${detailQuery.data.nickname} (@${detailQuery.data.username})`
        : `用户 #${value}`)
    : null;

  const handleSelect = (userId: string, label?: string | null) => {
    if (label) {
      setCachedLabel({ id: userId, label });
    }
    onChange(userId, label ?? null);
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
              <User className="size-3.5 shrink-0 text-muted-foreground" />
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
              placeholder="搜索昵称、用户名、邮箱或用户 ID..."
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
                  <CommandEmpty>未找到匹配的用户</CommandEmpty>
                )}

              {canUseDirectId && (
                <CommandGroup heading="按 ID 定位">
                  <CommandItem
                    value={`direct-${trimmedSearch}`}
                    onSelect={() => handleSelect(trimmedSearch)}
                  >
                    <Hash className="size-3.5 text-muted-foreground" />
                    <span className="font-mono text-xs">
                      直接筛选用户 #{trimmedSearch}
                    </span>
                  </CommandItem>
                </CommandGroup>
              )}

              {items.length > 0 && (
                <CommandGroup heading="普通用户">
                  {items.map((user) => {
                    const selected = value === user.id;
                    const label = `${user.nickname} (@${user.username})`;
                    return (
                      <CommandItem
                        key={user.id}
                        value={user.id}
                        onSelect={() => handleSelect(user.id, label)}
                        className="flex items-center gap-2.5 py-2"
                      >
                        <Check
                          className={cn(
                            "size-3.5 shrink-0 text-primary transition-opacity",
                            selected ? "opacity-100" : "opacity-0",
                          )}
                        />
                        <Avatar className="size-7 shrink-0">
                          <AvatarImage
                            src={user.avatarUrl ?? undefined}
                            alt={user.nickname}
                          />
                          <AvatarFallback className="bg-primary/12 text-[11px] font-medium text-primary">
                            {getAvatarFallback(user.nickname)}
                          </AvatarFallback>
                        </Avatar>
                        <div className="min-w-0 flex-1">
                          <p className="truncate text-sm font-medium">
                            {user.nickname}
                          </p>
                          <p className="truncate font-mono text-[11px] text-muted-foreground">
                            @{user.username} · #{user.id}
                          </p>
                        </div>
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
          aria-label="清除用户筛选"
          className="size-9 shrink-0 text-muted-foreground hover:text-foreground"
          onClick={() => onChange(null, null)}
        >
          <X className="size-3.5" />
        </Button>
      )}
    </div>
  );
}
