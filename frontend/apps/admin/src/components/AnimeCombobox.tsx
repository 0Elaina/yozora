import { type AdminAnimeListItem, PUBLISH_STATUS_LABELS } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Tv } from "lucide-react";
import { adminAnimeApi } from "@/lib/client";
import { AsyncEntityCombobox } from "./AsyncEntityCombobox";

export interface AnimeComboboxProps {
  value?: string;
  onChange: (animeId: string | null) => void;
  placeholder?: string;
  disabled?: boolean;
  className?: string;
}

/** 管理端番剧异步搜索选择器 */
export function AnimeCombobox({
  value,
  onChange,
  placeholder = "按番剧筛选",
  disabled,
  className,
}: AnimeComboboxProps) {
  return (
    <AsyncEntityCombobox<AdminAnimeListItem>
      value={value}
      onChange={onChange}
      queryKeyPrefix="animes"
      searchEntities={async (keyword) => {
        const res = await adminAnimeApi.pageAnimes({
          page: 1,
          size: 12,
          keyword: keyword || undefined,
        });
        return res.items;
      }}
      fetchEntityLabel={async (id) =>
        (await adminAnimeApi.getAnimeDetail(id)).title
      }
      getEntityLabel={(anime) => anime.title}
      icon={<Tv className="size-3.5 shrink-0 text-muted-foreground" />}
      placeholder={placeholder}
      searchPlaceholder="搜索番剧名称或粘贴番剧 ID..."
      emptyText="未找到匹配的番剧"
      groupHeading="番剧列表"
      fallbackPrefix="番剧"
      clearAriaLabel="清除番剧筛选"
      disabled={disabled}
      className={className}
      renderOption={(anime) => (
        <div className="flex min-w-0 flex-1 items-center justify-between gap-2">
          <div className="min-w-0">
            <p className="truncate text-sm font-medium">{anime.title}</p>
            <p className="truncate font-mono text-[11px] text-muted-foreground">
              #{anime.id}
              {anime.releaseYear ? ` · ${anime.releaseYear}` : ""}
            </p>
          </div>
          <Badge variant="secondary" className="shrink-0 text-[10px]">
            {PUBLISH_STATUS_LABELS[anime.publishStatus]}
          </Badge>
        </div>
      )}
    />
  );
}
