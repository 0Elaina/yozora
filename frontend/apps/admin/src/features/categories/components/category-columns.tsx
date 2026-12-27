import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminCategory,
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

export interface CategoryColumnsCallbacks {
  disableEdit: boolean;
  pendingStatusIds: ReadonlySet<string>;
  onToggleStatus: (category: AdminCategory, targetStatus: EnableStatus) => void;
  onEdit: (category: AdminCategory) => void;
  onDelete: (category: AdminCategory) => void;
}

export function createCategoryColumns({
  disableEdit,
  pendingStatusIds,
  onToggleStatus,
  onEdit,
  onDelete,
}: CategoryColumnsCallbacks): ColumnDef<AdminTableFeatures, AdminCategory>[] {
  return [
    createSelectionColumn<AdminCategory>(),
    {
      accessorKey: "name",
      header: "分类",
      cell: ({ row }) => {
        const category = row.original;
        return (
          <div className="min-w-0">
            <p className="truncate text-sm font-medium text-foreground">
              {category.name}
            </p>
            <p className="truncate font-mono text-xs text-muted-foreground">
              {category.code}
            </p>
          </div>
        );
      },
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
      accessorKey: "status",
      header: "状态",
      cell: ({ row }) => {
        const category = row.original;
        const enabled = category.status === "ENABLED";
        return (
          <div className="flex items-center gap-2">
            <Switch
              size="sm"
              checked={enabled}
              disabled={pendingStatusIds.has(category.id)}
              aria-label={`切换分类 ${category.name} 状态`}
              onCheckedChange={(checked) =>
                onToggleStatus(category, checked ? "ENABLED" : "DISABLED")
              }
            />
            <span className="text-xs text-muted-foreground">
              {ENABLE_STATUS_LABELS[category.status]}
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
        const category = row.original;
        return (
          <div className="flex items-center justify-end gap-1">
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={disableEdit || pendingStatusIds.has(category.id)}
              onClick={() => onEdit(category)}
            >
              <Pencil className="mr-1 size-3.5" />
              编辑
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="text-destructive hover:text-destructive"
              onClick={() => onDelete(category)}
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
