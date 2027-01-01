import type { ColumnDef } from "@tanstack/react-table";
import {
  type AdminCategory,
  ENABLE_STATUS_LABELS,
  type EnableStatus,
  formatDateTime,
} from "@yozora/shared";
import { Switch } from "@yozora/ui/components/switch";
import { Trash2 } from "lucide-react";
import {
  type AdminTableFeatures,
  createSelectionColumn,
} from "@/components/DataTable";
import { RowActionsMenu } from "@/components/RowActionsMenu";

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
          <div className="flex min-w-0 items-center gap-2.5">
            <span className="truncate text-sm font-medium text-foreground">
              {category.name}
            </span>
            <span className="shrink-0 rounded-md border border-border/75 bg-muted/65 px-2 py-0.5 font-mono text-xs text-muted-foreground">
              {category.code}
            </span>
          </div>
        );
      },
    },
    {
      accessorKey: "sortOrder",
      header: "排序权重",
      cell: ({ row }) => (
        <span className="whitespace-nowrap font-mono text-sm text-foreground/80">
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
          <div className="flex items-center gap-2.5 whitespace-nowrap">
            <Switch
              checked={enabled}
              disabled={pendingStatusIds.has(category.id)}
              aria-label={`切换分类 ${category.name} 状态`}
              onCheckedChange={(checked) =>
                onToggleStatus(category, checked ? "ENABLED" : "DISABLED")
              }
            />
            <span
              className={
                enabled
                  ? "text-sm font-medium text-emerald-700 dark:text-emerald-400"
                  : "text-sm text-muted-foreground"
              }
            >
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
        <span className="whitespace-nowrap font-mono text-sm text-muted-foreground">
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
          <RowActionsMenu
            primary={{
              label: "编辑",
              disabled: disableEdit || pendingStatusIds.has(category.id),
              onClick: () => onEdit(category),
            }}
            items={[
              {
                key: "delete",
                label: "删除分类",
                icon: Trash2,
                destructive: true,
                onClick: () => onDelete(category),
              },
            ]}
          />
        );
      },
    },
  ];
}
