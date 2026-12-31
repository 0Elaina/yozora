import {
  BROADCAST_WEEKDAY_LABELS,
  type ExternalAnimeCandidate,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Checkbox } from "@yozora/ui/components/checkbox";
import { cn } from "@yozora/ui/lib/utils";
import { ArrowUpRight, Eye, Star } from "lucide-react";
import { motion } from "motion/react";
import { Link } from "react-router";
import { ExternalCover } from "./ExternalCover";
import { ImportStatusBadge } from "./SyncBadges";

export interface ExternalCandidateCardProps {
  item: ExternalAnimeCandidate;
  selected: boolean;
  index: number;
  onToggleSelect: (item: ExternalAnimeCandidate) => void;
  onPreview: (externalId: string) => void;
}

/** 外部源候选番剧卡片（搜索结果与当季放送表共用） */
export function ExternalCandidateCard({
  item,
  selected,
  index,
  onToggleSelect,
  onPreview,
}: ExternalCandidateCardProps) {
  return (
    <motion.article
      initial={{ opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{
        duration: 0.24,
        delay: Math.min(index * 0.025, 0.2),
        ease: [0.22, 1, 0.36, 1],
      }}
      className={cn(
        "yozora-surface group relative flex gap-3.5 rounded-2xl p-3.5 transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/35",
        selected && "border-primary/50 ring-1 ring-primary/30",
      )}
    >
      <div className="relative shrink-0">
        <button
          type="button"
          onClick={() => onPreview(item.externalId)}
          aria-label={`预览 ${item.title}`}
          className="block focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring rounded-lg"
        >
          <ExternalCover
            src={item.coverUrl}
            alt={item.title}
            className="h-32 w-23 transition-transform duration-300 group-hover:scale-[1.02]"
          />
        </button>

        {!item.imported && (
          <div className="absolute top-1.5 left-1.5 rounded-md bg-background/85 p-0.5 shadow-xs backdrop-blur-xs">
            <Checkbox
              checked={selected}
              aria-label={`选择 ${item.title}`}
              onCheckedChange={() => onToggleSelect(item)}
            />
          </div>
        )}
      </div>

      <div className="flex min-w-0 flex-1 flex-col justify-between gap-2">
        <div className="space-y-1.5">
          <div className="flex items-start justify-between gap-2">
            <button
              type="button"
              onClick={() => onPreview(item.externalId)}
              className="line-clamp-2 text-left text-sm font-semibold leading-snug text-foreground transition-colors hover:text-primary"
            >
              {item.title}
            </button>
            <ImportStatusBadge imported={item.imported} />
          </div>

          {item.originalTitle && item.originalTitle !== item.title && (
            <p className="truncate text-xs text-muted-foreground">
              {item.originalTitle}
            </p>
          )}

          <div className="flex flex-wrap items-center gap-1.5 pt-0.5">
            {item.platform && (
              <Badge variant="secondary" className="text-[11px]">
                {item.platform}
              </Badge>
            )}
            {item.releaseDate && (
              <span className="text-xs text-muted-foreground tabular-nums">
                {item.releaseDate}
              </span>
            )}
            {item.broadcastWeekday && (
              <span className="text-xs text-muted-foreground">
                {BROADCAST_WEEKDAY_LABELS[item.broadcastWeekday]}
              </span>
            )}
            {item.totalEpisodes !== null && (
              <span className="text-xs text-muted-foreground tabular-nums">
                {item.totalEpisodes} 话
              </span>
            )}
            {item.externalScore !== null && (
              <span className="inline-flex items-center gap-0.5 text-xs font-medium text-primary tabular-nums">
                <Star className="size-3 fill-primary/20" />
                {item.externalScore.toFixed(1)}
              </span>
            )}
          </div>
        </div>

        <div className="flex items-center justify-between gap-2 pt-1">
          <span className="font-mono text-[11px] text-muted-foreground/80">
            #{item.externalId}
          </span>

          <div className="flex items-center gap-1.5">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 px-2.5 text-xs"
              onClick={() => onPreview(item.externalId)}
            >
              <Eye className="mr-1 size-3.5" />
              预览
            </Button>
            {item.imported && item.localAnimeId && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-7 px-2.5 text-xs"
                asChild
              >
                <Link to={`/animes/${item.localAnimeId}`}>
                  查看
                  <ArrowUpRight className="ml-0.5 size-3" />
                </Link>
              </Button>
            )}
          </div>
        </div>
      </div>
    </motion.article>
  );
}
