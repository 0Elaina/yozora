import { useQuery } from "@tanstack/react-query";
import { type ExternalAnimeCandidate, getErrorMessage } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { cn } from "@yozora/ui/lib/utils";
import { Check, Loader2, Search } from "lucide-react";
import { motion } from "motion/react";
import { useEffect, useState } from "react";
import { adminAnimeSyncApi } from "@/lib/client";
import { ExternalCover } from "./ExternalCover";

export interface BangumiQuickPickerProps {
  currentAnimeId: string;
  defaultKeyword: string;
  selectedExternalId: string;
  disabled?: boolean;
  onSelect: (candidate: ExternalAnimeCandidate) => void;
}

/** 绑定映射内嵌的 Bangumi 快捷检索选择器 */
export function BangumiQuickPicker({
  currentAnimeId,
  defaultKeyword,
  selectedExternalId,
  disabled,
  onSelect,
}: BangumiQuickPickerProps) {
  const [input, setInput] = useState(defaultKeyword);
  const [submittedKeyword, setSubmittedKeyword] = useState("");

  useEffect(() => {
    setInput(defaultKeyword);
    setSubmittedKeyword("");
  }, [defaultKeyword]);

  const searchQuery = useQuery({
    queryKey: [
      "admin",
      "anime-sync",
      "quick-pick",
      "BANGUMI",
      submittedKeyword,
    ],
    queryFn: ({ signal }) =>
      adminAnimeSyncApi.search(
        { keyword: submittedKeyword, page: 1, size: 8 },
        signal,
      ),
    enabled: submittedKeyword.length > 0,
    staleTime: 60_000,
  });

  const triggerSearch = () => {
    const trimmed = input.trim();
    if (!trimmed) return;
    setSubmittedKeyword(trimmed);
  };

  const items = searchQuery.data?.items ?? [];

  return (
    <div className="space-y-2.5 rounded-xl border border-border/70 bg-background/50 p-3.5">
      <div className="flex flex-wrap items-center gap-2">
        <div className="relative min-w-44 flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-3.5 -translate-y-1/2 text-muted-foreground" />
          <Input
            value={input}
            disabled={disabled}
            maxLength={100}
            placeholder="搜索 Bangumi 条目以填入 ID"
            className="h-8.5 pl-8.5 text-xs"
            onChange={(event) => setInput(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter") {
                event.preventDefault();
                triggerSearch();
              }
            }}
          />
        </div>
        <Button
          type="button"
          variant="secondary"
          size="sm"
          className="h-8.5"
          disabled={disabled || !input.trim() || searchQuery.isFetching}
          onClick={triggerSearch}
        >
          {searchQuery.isFetching ? (
            <Loader2 className="mr-1.5 size-3.5 animate-spin" />
          ) : (
            <Search className="mr-1.5 size-3.5" />
          )}
          检索
        </Button>
      </div>

      {searchQuery.isError && (
        <p className="text-xs text-destructive">
          {getErrorMessage(searchQuery.error, "检索失败")}
        </p>
      )}

      {submittedKeyword && searchQuery.isSuccess && items.length === 0 && (
        <p className="py-2 text-center text-xs text-muted-foreground">
          未找到匹配条目
        </p>
      )}

      {items.length > 0 && (
        <motion.div
          initial={{ opacity: 0, y: 4 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }}
          className="max-h-64 divide-y divide-border/60 overflow-y-auto rounded-lg border border-border/70 bg-background/80"
        >
          {items.map((item) => {
            const boundOther =
              item.imported && item.localAnimeId !== currentAnimeId;
            const picked = selectedExternalId.trim() === item.externalId;

            return (
              <button
                key={item.externalId}
                type="button"
                disabled={disabled || boundOther}
                onClick={() => onSelect(item)}
                className={cn(
                  "flex w-full items-center gap-3 px-3 py-2 text-left transition-colors",
                  boundOther
                    ? "cursor-not-allowed opacity-55"
                    : "hover:bg-primary/5",
                  picked && "bg-primary/8",
                )}
              >
                <ExternalCover
                  src={item.coverUrl}
                  alt={item.title}
                  className="h-11 w-8 shrink-0 rounded-md"
                />
                <div className="min-w-0 flex-1">
                  <div className="flex items-center gap-1.5">
                    <span className="truncate text-xs font-medium text-foreground">
                      {item.title}
                    </span>
                    <span className="shrink-0 font-mono text-[11px] text-muted-foreground">
                      #{item.externalId}
                    </span>
                  </div>
                  <div className="mt-0.5 flex flex-wrap items-center gap-2 text-[11px] text-muted-foreground">
                    {item.originalTitle && (
                      <span className="truncate">{item.originalTitle}</span>
                    )}
                    {item.releaseDate && (
                      <span className="shrink-0 tabular-nums">
                        {item.releaseDate}
                      </span>
                    )}
                  </div>
                </div>
                <div className="shrink-0">
                  {boundOther ? (
                    <Badge variant="outline" className="text-[11px]">
                      已绑定他番
                    </Badge>
                  ) : picked ? (
                    <Check className="size-4 text-primary" />
                  ) : (
                    <span className="text-xs text-primary">选用</span>
                  )}
                </div>
              </button>
            );
          })}
        </motion.div>
      )}
    </div>
  );
}
