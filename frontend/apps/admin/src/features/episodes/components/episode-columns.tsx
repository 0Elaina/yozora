import type { ColumnDef } from "@tanstack/react-table";
import type {
  AdminEpisodeListItem,
  ManageablePublishStatus,
} from "@yozora/shared";
import { ArrowDownToLine, ArrowUpFromLine, Pencil, Trash2 } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";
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
        <span className="whitespace-nowrap font-mono text-sm text-muted-foreground">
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
          <button
            type="button"
            disabled={isRefreshing}
            onClick={() => onManageVideos(ep)}
            title="点击打开分集视频与转码版本抽屉"
            className="whitespace-nowrap rounded-lg transition-opacity hover:opacity-80 disabled:pointer-events-none disabled:opacity-50"
          >
            <EpisodeVideoStatusBadge
              activeVideoId={ep.activeVideoId}
              durationSeconds={ep.durationSeconds}
              hasProcessingVideo={ep.hasProcessingVideo}
            />
          </button>
        );
      },
    },
    {
      accessorKey: "sortOrder",
      header: "排序",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-sm text-foreground/80">
          {row.original.sortOrder}
        </span>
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
        const ep = row.original;
        const isPublished = ep.publishStatus === "PUBLISHED";
        return (
          <RowActionsMenu
            primary={{
              label: "视频",
              disabled: isRefreshing,
              onClick: () => onManageVideos(ep),
            }}
            items={[
              {
                key: "edit",
                label: "编辑分集",
                icon: Pencil,
                disabled: isRefreshing,
                onClick: () => onEdit(ep),
              },
              {
                key: "publish",
                label: isPublished ? "下架" : "上架",
                icon: isPublished ? ArrowDownToLine : ArrowUpFromLine,
                disabled: isRefreshing,
                onClick: () =>
                  onRequestPublishStatus(
                    ep,
                    isPublished ? "OFFLINE" : "PUBLISHED",
                  ),
              },
              {
                key: "delete",
                label: "删除分集",
                icon: Trash2,
                destructive: true,
                separatorBefore: true,
                disabled: isPublished || isRefreshing,
                title: isPublished
                  ? "已上架分集不可直接删除，请先下架"
                  : undefined,
                onClick: () => onRequestDelete(ep),
              },
            ]}
          />
        );
      },
    },
  ];
}
