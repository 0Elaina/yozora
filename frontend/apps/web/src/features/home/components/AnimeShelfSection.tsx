import { Button } from "@yozora/ui/components/button";
import { ArrowRight } from "lucide-react";
import { Link } from "react-router";
import {
  AnimeCard,
  type AnimeCardData,
  AnimeCardSkeleton,
} from "@/components/AnimeCard";
import { StaggerGrid, StaggerItem } from "@/components/MotionPrimitives";

export interface AnimeShelfSectionProps {
  title: string;
  moreHref: string;
  moreLabel?: string;
  items: AnimeCardData[];
  isLoading: boolean;
  isError: boolean;
  onRetry: () => void;
  showRank?: boolean;
}

/** 首页通用精选番剧陈列区块 */
export function AnimeShelfSection({
  title,
  moreHref,
  moreLabel = "查看全部",
  items,
  isLoading,
  isError,
  onRetry,
  showRank = false,
}: AnimeShelfSectionProps) {
  if (!isLoading && !isError && items.length === 0) {
    return null;
  }

  return (
    <section className="space-y-5">
      <div className="flex items-center justify-between gap-4">
        <h2 className="font-display text-xl font-semibold tracking-tight">
          {title}
        </h2>
        <Link
          to={moreHref}
          className="inline-flex items-center gap-1 text-sm text-muted-foreground transition-colors hover:text-primary"
        >
          {moreLabel}
          <ArrowRight className="size-4" />
        </Link>
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-4 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {Array.from({ length: 6 }, (_, idx) => `shelf-sk-${idx}`).map(
            (key) => (
              <AnimeCardSkeleton key={key} />
            ),
          )}
        </div>
      ) : isError ? (
        <div className="yozora-surface flex items-center justify-between rounded-2xl px-5 py-4 text-sm text-muted-foreground">
          <span>{title}加载失败</span>
          <Button type="button" variant="outline" size="sm" onClick={onRetry}>
            重试
          </Button>
        </div>
      ) : (
        <StaggerGrid className="grid grid-cols-2 gap-5 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-6">
          {items.map((anime, idx) => (
            <StaggerItem key={anime.id}>
              <AnimeCard anime={anime} rank={showRank ? idx + 1 : undefined} />
            </StaggerItem>
          ))}
        </StaggerGrid>
      )}
    </section>
  );
}
