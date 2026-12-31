import type { ColumnDef } from "@tanstack/react-table";
import type {
  AdminEpisodeListItem,
  ManageablePublishStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  ArrowDownToLine,
  ArrowUpFromLine,
  Clapperboard,
  Pencil,
  Trash2,
} from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { PublishStatusBadge } from "@/features/animes/components/AnimeBadges";
import { EpisodeTypeBadge, EpisodeVideoStatusBadge } from "./EpisodeBadges";

export interface EpisodeColumnsCallbacks {
  isRefreshing: boolean;
  onManageVideos: (episode: AdminEpisodeListItem) => void;
  onEdit: (episode: AdminEpisodeListItem) => void;
  onRequestPublishStatus: (
    episode: AdminEpisodeListItem,
    targetStatus: ManageablePublishStatus,
  ) => void;
  onRequestDelete: (episode: AdminEpisodeListItem) => void;
}

export function createEpisodeColumns({
  isRefreshing,
  onManageVideos,
  onEdit,
  onRequestPublishStatus,
  onRequestDelete,
}: EpisodeColumnsCallbacks): ColumnDef<
  AdminTableFeatures,
  AdminEpisodeListItem
>[] {
  return [
    createSelectionColumn<AdminEpisodeListItem>(),
    {
      accessorKey: "episodeNumber",
      header: "分集",
      cell: ({ row }) => {
        const ep = row.original;
        return (
          <div className="flex min-w-52 items-center gap-2.5">
            <EpisodeTypeBadge type={ep.episodeType} />
            <div className="min-w-0">
              <p className="truncate text-sm font-medium text-foreground">
                <span className="mr-1.5 font-mono">
                  第 {ep.episodeNumber} 集
                </span>
                {ep.title ? (
                  ep.title
                ) : (
                  <span className="font-normal text-muted-foreground">
                    未设标题
                  </span>
                )}
              </p>
              {ep.originalTitle && (
                <p className="mt-0.5 truncate text-xs text-muted-foreground">
                  {ep.originalTitle}
                </p>
              )}
            </div>
          </div>
        );
      },
    },
    {
      accessorKey: "airDate",
      header: "首播日期",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {row.original.airDate ?? "-"}
        </span>
      ),
    },
    {
      id: "video",
      header: "视频状态",
      cell: ({ row }) => {
        const ep = row.original;
        return (
          <EpisodeVideoStatusBadge
            activeVideoId={ep.activeVideoId}
            durationSeconds={ep.durationSeconds}
            hasProcessingVideo={ep.hasProcessingVideo}
          />
        );
      },
    },
    {
      accessorKey: "sortOrder",
      header: "排序",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {row.original.sortOrder}
        </span>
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
        const ep = row.original;
        const isPublished = ep.publishStatus === "PUBLISHED";
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isRefreshing}
              onClick={() => onManageVideos(ep)}
            >
              <Clapperboard className="mr-1 size-3.5" />
              视频
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isRefreshing}
              onClick={() => onEdit(ep)}
            >
              <Pencil className="mr-1 size-3.5" />
              编辑
            </Button>
            {isPublished ? (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                disabled={isRefreshing}
                onClick={() => onRequestPublishStatus(ep, "OFFLINE")}
              >
                <ArrowDownToLine className="mr-1 size-3.5" />
                下架
              </Button>
            ) : (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                disabled={isRefreshing}
                onClick={() => onRequestPublishStatus(ep, "PUBLISHED")}
              >
                <ArrowUpFromLine className="mr-1 size-3.5" />
                上架
              </Button>
            )}
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isPublished || isRefreshing}
              title={
                isPublished ? "已上架分集不可直接删除，请先下架" : undefined
              }
              className="text-destructive hover:text-destructive"
              onClick={() => onRequestDelete(ep)}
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
