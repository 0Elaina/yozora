import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminAnimeListItem,
  ANIME_REGION_LABELS,
  ANIME_SEASON_LABELS,
  type ManageablePublishStatus,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  ImageOff,
  ListVideo,
  Pencil,
  Trash2,
} from "lucide-react";
import { Link } from "react-router";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { BroadcastStatusBadge, PublishStatusBadge } from "./AnimeBadges";

export interface AnimeColumnsCallbacks {
  onRequestPublishStatus: (
    anime: AdminAnimeListItem,
    targetStatus: ManageablePublishStatus,
  ) => void;
  onRequestDelete: (anime: AdminAnimeListItem) => void;
}

export function createAnimeColumns({
  onRequestPublishStatus,
  onRequestDelete,
}: AnimeColumnsCallbacks): ColumnDef<AdminTableFeatures, AdminAnimeListItem>[] {
  return [
    createSelectionColumn<AdminAnimeListItem>(),
    {
      accessorKey: "title",
      header: "番剧",
      cell: ({ row }) => {
        const anime = row.original;
        return (
          <div className="flex min-w-56 items-center gap-3">
            {anime.coverUrl ? (
              <img
                src={anime.coverUrl}
                alt={anime.title}
                className="h-14 w-10.5 shrink-0 rounded-md border border-border/60 object-cover bg-muted"
              />
            ) : (
              <div className="flex h-14 w-10.5 shrink-0 items-center justify-center rounded-md border border-dashed border-border/80 bg-muted/50 text-muted-foreground">
                <ImageOff className="size-4" />
              </div>
            )}
            <div className="min-w-0">
              <Link
                to={`/animes/${anime.id}`}
                className="block truncate text-sm font-medium text-foreground hover:text-primary"
              >
                {anime.title}
              </Link>
              {anime.originalTitle && (
                <p className="mt-0.5 truncate text-xs text-muted-foreground">
                  {anime.originalTitle}
                </p>
              )}
            </div>
          </div>
        );
      },
    },
    {
      id: "taxonomy",
      header: "分类 / 标签",
      cell: ({ row }) => {
        const anime = row.original;
        const visibleTags = anime.tags.slice(0, 2);
        const hiddenCount = anime.tags.length - visibleTags.length;
        return (
          <div className="space-y-1">
            <p className="text-xs font-medium text-foreground">
              {anime.category.name}
            </p>
            {visibleTags.length > 0 && (
              <div className="flex flex-wrap gap-1">
                {visibleTags.map((tag) => (
                  <Badge
                    key={tag.id}
                    variant="secondary"
                    className="px-1.5 py-0 text-[11px] font-normal"
                  >
                    {tag.name}
                  </Badge>
                ))}
                {hiddenCount > 0 && (
                  <span className="text-[11px] text-muted-foreground">
                    +{hiddenCount}
                  </span>
                )}
              </div>
            )}
          </div>
        );
      },
    },
    {
      id: "meta",
      header: "放送信息",
      cell: ({ row }) => {
        const anime = row.original;
        const parts: string[] = [];
        if (anime.releaseYear) parts.push(`${anime.releaseYear}`);
        if (anime.releaseSeason) {
          parts.push(ANIME_SEASON_LABELS[anime.releaseSeason]);
        }
        if (anime.region) parts.push(ANIME_REGION_LABELS[anime.region]);
        return (
          <div className="space-y-0.5 text-xs text-muted-foreground">
            <p>{parts.length > 0 ? parts.join(" · ") : "-"}</p>
            <p className="font-mono">
              {anime.totalEpisodes
                ? `共 ${anime.totalEpisodes} 集`
                : "集数未定"}
            </p>
          </div>
        );
      },
    },
    {
      accessorKey: "broadcastStatus",
      header: "连载",
      cell: ({ row }) => (
        <BroadcastStatusBadge status={row.original.broadcastStatus} />
      ),
    },
    {
      accessorKey: "publishStatus",
      header: "状态",
      cell: ({ row }) => (
        <PublishStatusBadge status={row.original.publishStatus} />
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const anime = row.original;
        const isPublished = anime.publishStatus === "PUBLISHED";
        return (
          <div className="flex items-center justify-end gap-1">
            <Button type="button" variant="ghost" size="sm" asChild>
              <Link to={`/animes/${anime.id}`}>
                <Pencil className="mr-1 size-3.5" />
                编辑
              </Link>
            </Button>
            <Button type="button" variant="ghost" size="sm" asChild>
              <Link to={`/animes/${anime.id}/episodes`}>
                <ListVideo className="mr-1 size-3.5" />
                分集
              </Link>
            </Button>
            {isPublished ? (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => onRequestPublishStatus(anime, "OFFLINE")}
              >
                <ArrowDownToLine className="mr-1 size-3.5" />
                下架
              </Button>
            ) : (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => onRequestPublishStatus(anime, "PUBLISHED")}
              >
                <ArrowUpFromLine className="mr-1 size-3.5" />
                上架
              </Button>
            )}
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isPublished}
              title={
                isPublished ? "已上架番剧不可直接删除，请先下架" : undefined
              }
              className="text-destructive hover:text-destructive"
              onClick={() => onRequestDelete(anime)}
            >
              <Trash2 className="mr-1 size-3.5" />
              删除
            </Button>
          </div>
        );
      },
    },
  ];
}
