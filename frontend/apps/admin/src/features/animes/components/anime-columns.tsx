import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminAnimeListItem,
  ANIME_REGION_LABELS,
  ANIME_SEASON_LABELS,
  type ManageablePublishStatus,
} from "@yozora/shared";
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  ImageOff,
  ListVideo,
  RefreshCw,
  Trash2,
} from "lucide-react";
import { Link } from "react-router";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";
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
          <div className="flex min-w-56 items-center gap-3.5">
            {anime.coverUrl ? (
              <img
                src={anime.coverUrl}
                alt={anime.title}
                className="h-14 w-10.5 shrink-0 rounded-md border border-border/55 bg-muted object-cover"
              />
            ) : (
              <div className="flex h-14 w-10.5 shrink-0 items-center justify-center rounded-md border border-dashed border-border/80 bg-muted/40 text-muted-foreground">
                <ImageOff className="size-4" />
              </div>
            )}
            <div className="min-w-0">
              <Link
                to={`/animes/${anime.id}`}
                className="block truncate text-sm font-medium text-foreground transition-colors hover:text-primary"
              >
                {anime.title}
              </Link>
              <p className="mt-0.5 truncate text-xs text-muted-foreground">
                {[anime.category.name, anime.originalTitle]
                  .filter(Boolean)
                  .join(" · ")}
              </p>
            </div>
          </div>
        );
      },
    },
    {
      id: "meta",
      header: "放送",
      cell: ({ row }) => {
        const anime = row.original;
        const parts: string[] = [];
        if (anime.releaseYear) parts.push(`${anime.releaseYear}`);
        if (anime.releaseSeason) {
          parts.push(ANIME_SEASON_LABELS[anime.releaseSeason]);
        }
        if (anime.region) parts.push(ANIME_REGION_LABELS[anime.region]);
        return (
          <div className="space-y-0.5 whitespace-nowrap">
            <p className="text-sm text-foreground/85">
              {parts.length > 0 ? parts.join(" · ") : "-"}
            </p>
            <p className="font-mono text-xs text-muted-foreground">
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
        <div className="whitespace-nowrap">
          <BroadcastStatusBadge status={row.original.broadcastStatus} />
        </div>
      ),
    },
    {
      accessorKey: "publishStatus",
      header: "状态",
      cell: ({ row }) => (
        <div className="whitespace-nowrap">
          <PublishStatusBadge status={row.original.publishStatus} />
        </div>
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const anime = row.original;
        const isPublished = anime.publishStatus === "PUBLISHED";
        return (
          <RowActionsMenu
            primary={{ label: "管理", to: `/animes/${anime.id}` }}
            items={[
              {
                key: "episodes",
                label: "分集管理",
                icon: ListVideo,
                to: `/animes/${anime.id}/episodes`,
              },
              {
                key: "sync",
                label: "外源同步",
                icon: RefreshCw,
                to: `/animes/${anime.id}/sync`,
              },
              {
                key: "publish",
                label: isPublished ? "下架" : "上架",
                icon: isPublished ? ArrowDownToLine : ArrowUpFromLine,
                separatorBefore: true,
                onClick: () =>
                  onRequestPublishStatus(
                    anime,
                    isPublished ? "OFFLINE" : "PUBLISHED",
                  ),
              },
              {
                key: "delete",
                label: "删除番剧",
                icon: Trash2,
                destructive: true,
                disabled: isPublished,
                title: isPublished
                  ? "已上架番剧不可直接删除，请先下架"
                  : undefined,
                onClick: () => onRequestDelete(anime),
              },
            ]}
          />
        );
      },
    },
  ];
}
