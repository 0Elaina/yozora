import {
  type ColumnDef,
  type OnChangeFn,
  type RowData,
  type RowSelectionState,
  rowSelectionFeature,
  tableFeatures,
  useTable,
} from "@tanstack/react-table";
import { Button } from "@yozora/ui/components/button";
import { Checkbox } from "@yozora/ui/components/checkbox";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@yozora/ui/components/table";
import { ChevronLeft, ChevronRight } from "lucide-react";

export const adminTableFeatures = tableFeatures({
  rowSelectionFeature,
});

export type AdminTableFeatures = typeof adminTableFeatures;

/** 复用行多选列定义，供管理端所有支持批量操作的列表使用 */
export function createSelectionColumn<TData extends RowData>(): ColumnDef<
  AdminTableFeatures,
  TData
> {
  return {
    id: "select",
    header: ({ table }) => (
      <Checkbox
        aria-label="全选当前页"
        checked={
          table.getIsAllPageRowsSelected()
            ? true
            : table.getIsSomePageRowsSelected()
              ? "indeterminate"
              : false
        }
        onCheckedChange={(checked) =>
          table.toggleAllPageRowsSelected(Boolean(checked))
        }
      />
    ),
    cell: ({ row }) => (
      <Checkbox
        aria-label="选择当前行"
        checked={row.getIsSelected()}
        onCheckedChange={(checked) => row.toggleSelected(Boolean(checked))}
      />
    ),
  };
}

export interface DataTableProps<TData extends RowData> {
  columns: ColumnDef<AdminTableFeatures, TData>[];
  data: TData[];
  getRowId: (row: TData) => string;
  isLoading?: boolean;
  isFetching?: boolean;
  emptyText?: string;
  rowSelection?: RowSelectionState;
  onRowSelectionChange?: OnChangeFn<RowSelectionState>;
  pagination?: {
    page: number;
    size: number;
    total: number;
    onPageChange: (page: number) => void;
    onSizeChange: (size: number) => void;
  };
}

const PAGE_SIZE_OPTIONS = [10, 20, 50, 100] as const;

/** 基于 TanStack Table v9 的管理端轻量表格渲染壳 */
export function DataTable<TData extends RowData>({
  columns,
  data,
  getRowId,
  isLoading = false,
  isFetching = false,
  emptyText = "暂无数据",
  rowSelection,
  onRowSelectionChange,
  pagination,
}: DataTableProps<TData>) {
  const table = useTable({
    features: adminTableFeatures,
    data,
    columns,
    getRowId,
    enableRowSelection: Boolean(onRowSelectionChange),
    ...(rowSelection ? { state: { rowSelection } } : {}),
    ...(onRowSelectionChange ? { onRowSelectionChange } : {}),
  });

  const rows = table.getRowModel().rows;
  const totalPages = pagination
    ? Math.max(1, Math.ceil(pagination.total / pagination.size))
    : 1;

  return (
    <div className="space-y-4">
      <div className="admin-card overflow-hidden rounded-2xl">
        <Table>
          <TableHeader>
            {table.getHeaderGroups().map((headerGroup) => (
              <TableRow key={headerGroup.id}>
                {headerGroup.headers.map((header) => (
                  <TableHead key={header.id}>
                    {header.isPlaceholder ? null : (
                      <table.FlexRender header={header} />
                    )}
                  </TableHead>
                ))}
              </TableRow>
            ))}
          </TableHeader>
          <TableBody
            className={
              isFetching && !isLoading
                ? "opacity-60 transition-opacity"
                : undefined
            }
          >
            {isLoading ? (
              Array.from({ length: 5 }, (_, idx) => `skeleton-${idx}`).map(
                (rowKey) => (
                  <TableRow key={rowKey}>
                    {columns.map((col, colIdx) => (
                      <TableCell key={`${rowKey}-${col.id ?? `col-${colIdx}`}`}>
                        <Skeleton className="h-5 w-full max-w-40" />
                      </TableCell>
                    ))}
                  </TableRow>
                ),
              )
            ) : rows.length === 0 ? (
              <TableRow>
                <TableCell
                  colSpan={columns.length}
                  className="h-32 text-center text-sm text-muted-foreground"
                >
                  {emptyText}
                </TableCell>
              </TableRow>
            ) : (
              rows.map((row) => (
                <TableRow
                  key={row.id}
                  data-state={row.getIsSelected() ? "selected" : undefined}
                >
                  {row.getAllCells().map((cell) => (
                    <TableCell key={cell.id}>
                      <table.FlexRender cell={cell} />
                    </TableCell>
                  ))}
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
      </div>

      {pagination && (
        <div className="flex flex-wrap items-center justify-between gap-3 px-1 text-sm text-muted-foreground">
          <div className="flex items-center gap-2.5">
            <span>共 {pagination.total} 条</span>
            <Select
              value={String(pagination.size)}
              onValueChange={(value) => pagination.onSizeChange(Number(value))}
            >
              <SelectTrigger className="h-8 w-26 bg-card">
                <SelectValue />
              </SelectTrigger>
              <SelectContent>
                {PAGE_SIZE_OPTIONS.map((opt) => (
                  <SelectItem key={opt} value={String(opt)}>
                    {opt} 条/页
                  </SelectItem>
                ))}
              </SelectContent>
            </Select>
          </div>

          <div className="flex items-center gap-2">
            <span className="font-mono text-[13px]">
              {pagination.page} / {totalPages}
            </span>
            <Button
              type="button"
              variant="outline"
              size="icon"
              className="size-8 bg-card"
              disabled={pagination.page <= 1 || isFetching}
              aria-label="上一页"
              onClick={() => pagination.onPageChange(pagination.page - 1)}
            >
              <ChevronLeft className="size-4" />
            </Button>
            <Button
              type="button"
              variant="outline"
              size="icon"
              className="size-8 bg-card"
              disabled={pagination.page >= totalPages || isFetching}
              aria-label="下一页"
              onClick={() => pagination.onPageChange(pagination.page + 1)}
            >
              <ChevronRight className="size-4" />
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
