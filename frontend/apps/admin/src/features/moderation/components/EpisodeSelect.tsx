import { useQuery } from "@tanstack/react-query";
import { EPISODE_TYPE_LABELS } from "@yozora/shared";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { adminEpisodeApi } from "@/lib/client";

const ALL_VALUE = "__ALL__";

export interface EpisodeSelectProps {
  animeId?: string;
  value?: string;
  onChange: (episodeId: string | null) => void;
  disabled?: boolean;
  placeholder?: string;
  className?: string;
}

/** 选定番剧后联动加载的分集下拉选择器 */
export function EpisodeSelect({
  animeId,
  value,
  onChange,
  disabled = false,
  placeholder = "全部分集",
  className = "w-56",
}: EpisodeSelectProps) {
  const episodesQuery = useQuery({
    queryKey: ["admin", "episodes", "select-options", animeId],
    queryFn: () => adminEpisodeApi.listEpisodes(animeId as string),
    enabled: Boolean(animeId),
    staleTime: 60_000,
  });

  const episodes = episodesQuery.data ?? [];
  const hasSelectedInList =
    !value || episodes.some((episode) => episode.id === value);
  const isDisabled = disabled || !animeId || episodesQuery.isLoading;

  return (
    <Select
      value={value ?? ALL_VALUE}
      disabled={isDisabled}
      onValueChange={(next) => onChange(next === ALL_VALUE ? null : next)}
    >
      <SelectTrigger className={className}>
        <SelectValue
          placeholder={
            !animeId
              ? "先选番剧再选分集"
              : episodesQuery.isLoading
                ? "加载分集中..."
                : placeholder
          }
        />
      </SelectTrigger>
      <SelectContent>
        <SelectItem value={ALL_VALUE}>{placeholder}</SelectItem>
        {!hasSelectedInList && value && (
          <SelectItem value={value}>分集 #{value}</SelectItem>
        )}
        {episodes.map((ep) => (
          <SelectItem key={ep.id} value={ep.id}>
            {EPISODE_TYPE_LABELS[ep.episodeType]} 第 {ep.episodeNumber} 集
            {ep.title ? ` · ${ep.title}` : ""}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}
