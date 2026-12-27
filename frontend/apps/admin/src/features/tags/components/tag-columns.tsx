import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminTag,
  ENABLE_STATUS_LABELS,
  type EnableStatus,
  formatDateTime,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Switch } from "@yozora/ui/components/switch";
import { Pencil, Trash2 } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";

export interface TagColumnsCallbacks {
  disableEdit: boolean;
  pendingStatusIds: ReadonlySet<string>;
  pendingFeaturedIds: ReadonlySet<string>;
  onToggleStatus: (tag: AdminTag, targetStatus: EnableStatus) => void;
  onToggleFeatured: (tag: AdminTag, featured: boolean) => void;
  onEdit: (tag: AdminTag) => void;
  onDelete: (tag: AdminTag) => void;
}

export function createTagColumns({
  disableEdit,
  pendingStatusIds,
  pendingFeaturedIds,
  onToggleStatus,
  onToggleFeatured,
  onEdit,
  onDelete,
}: TagColumnsCallbacks): ColumnDef<AdminTableFeatures, AdminTag>[] {
  return [
    createSelectionColumn<AdminTag>(),
    {
      accessorKey: "name",
      header: "标签名称",
      cell: ({ row }) => (
        <span className="text-sm font-medium text-foreground">
          {row.original.name}
        </span>
      ),
    },
    {
      accessorKey: "sortOrder",
      header: "排序权重",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {row.original.sortOrder}
        </span>
      ),
    },
    {
      accessorKey: "featured",
      header: "推荐",
      cell: ({ row }) => {
        const tag = row.original;
        return (
          <div className="flex items-center gap-2">
            <Switch
              size="sm"
              checked={tag.featured}
              disabled={pendingFeaturedIds.has(tag.id)}
              aria-label={`切换标签 ${tag.name} 推荐状态`}
              onCheckedChange={(checked) => onToggleFeatured(tag, checked)}
            />
            <span className="text-xs text-muted-foreground">
              {tag.featured ? "推荐" : "普通"}
            </span>
          </div>
        );
      },
    },
    {
      accessorKey: "status",
      header: "状态",
      cell: ({ row }) => {
        const tag = row.original;
        const enabled = tag.status === "ENABLED";
        return (
          <div className="flex items-center gap-2">
            <Switch
              size="sm"
              checked={enabled}
              disabled={pendingStatusIds.has(tag.id)}
              aria-label={`切换标签 ${tag.name} 启用状态`}
              onCheckedChange={(checked) =>
                onToggleStatus(tag, checked ? "ENABLED" : "DISABLED")
              }
            />
            <span className="text-xs text-muted-foreground">
              {ENABLE_STATUS_LABELS[tag.status]}
            </span>
          </div>
        );
      },
    },
    {
      accessorKey: "updatedAt",
      header: "更新时间",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-muted-foreground">
          {formatDateTime(row.original.updatedAt)}
        </span>
      ),
    },
    {
      id: "actions",
      header: () => <div className="text-right">操作</div>,
      cell: ({ row }) => {
        const tag = row.original;
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={
                disableEdit ||
                pendingFeaturedIds.has(tag.id) ||
                pendingStatusIds.has(tag.id)
              }
              onClick={() => onEdit(tag)}
            >
              <Pencil className="mr-1 size-3.5" />
              编辑
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="text-destructive hover:text-destructive"
              onClick={() => onDelete(tag)}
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
