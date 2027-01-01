import { useMutation } from "@tanstack/react-query";
import type { RowSelectionState } from "@tanstack/react-table";
import { ADMIN_BATCH_LIMIT } from "@yozora/shared";
import { useMemo, useState } from "react";
import { toast } from "sonner";
import { adminQueryClient } from "@/lib/client";

export type ModerationConfirmAction<T, S extends string> =
  | { type: "delete-single"; item: T }
  | { type: "delete-batch"; items: T[]; ids: string[] }
  | { type: "status-batch"; items: T[]; ids: string[]; status: S };

export interface UseModerationActionsOptions<
  T extends { id: string },
  S extends string,
> {
  queryKeyPrefix: readonly string[];
  items: T[];
  rowSelection: RowSelectionState;
  clearSelection: () => void;
  restrictStatus: S;
  entityName: string;
  restrictVerb: string;
  updateStatus: (id: string, status: S) => Promise<void>;
  batchUpdateStatus: (ids: string[], status: S) => Promise<void>;
  deleteOne: (id: string) => Promise<void>;
  batchDelete: (ids: string[]) => Promise<void>;
  getSingleDeleteToast?: (item: T) => string;
  onItemStatusChanged?: (ids: string[], status: S) => void;
  onItemsDeleted?: (ids: string[]) => void;
}

/** 社区治理通用的单条/批量状态切换与逻辑删除 Mutation 状态机 */
export function useModerationActions<
  T extends { id: string },
  S extends string,
>({
  queryKeyPrefix,
  items,
  rowSelection,
  clearSelection,
  restrictStatus,
  entityName,
  restrictVerb,
  updateStatus,
  batchUpdateStatus,
  deleteOne,
  batchDelete,
  getSingleDeleteToast,
  onItemStatusChanged,
  onItemsDeleted,
}: UseModerationActionsOptions<T, S>) {
  const [pendingConfirm, setPendingConfirm] = useState<ModerationConfirmAction<
    T,
    S
  > | null>(null);

  const selectedItems = useMemo(
    () => items.filter((item) => rowSelection[item.id]),
    [items, rowSelection],
  );

  const invalidate = () => {
    void adminQueryClient.invalidateQueries({ queryKey: queryKeyPrefix });
  };

  const singleStatusMutation = useMutation({
    mutationFn: ({ id, targetStatus }: { id: string; targetStatus: S }) =>
      updateStatus(id, targetStatus),
    onSuccess(_data, vars) {
      toast.success(
        vars.targetStatus === restrictStatus
          ? `已${restrictVerb}该${entityName}`
          : `已恢复${entityName}正常`,
      );
      onItemStatusChanged?.([vars.id], vars.targetStatus);
      invalidate();
    },
  });

  const confirmMutation = useMutation({
    mutationFn: async (action: ModerationConfirmAction<T, S>) => {
      if (action.type === "delete-single") {
        await deleteOne(action.item.id);
      } else if (action.type === "delete-batch") {
        await batchDelete(action.ids);
      } else {
        await batchUpdateStatus(action.ids, action.status);
      }
    },
    onSuccess(_data, action) {
      setPendingConfirm(null);
      clearSelection();
      if (action.type === "delete-single") {
        onItemsDeleted?.([action.item.id]);
        toast.success(
          getSingleDeleteToast?.(action.item) ?? `已逻辑删除该${entityName}`,
        );
      } else if (action.type === "delete-batch") {
        onItemsDeleted?.(action.ids);
        toast.success(`已批量删除 ${action.ids.length} 条${entityName}`);
      } else {
        onItemStatusChanged?.(action.ids, action.status);
        toast.success(
          action.status === restrictStatus
            ? `已批量${restrictVerb} ${action.ids.length} 条${entityName}`
            : `已批量恢复 ${action.ids.length} 条${entityName}`,
        );
      }
      invalidate();
    },
  });

  const requestBatch = (mode: "restrict" | "restore" | "delete") => {
    if (selectedItems.length === 0) return;
    if (selectedItems.length > ADMIN_BATCH_LIMIT) {
      toast.error(`单次批量操作最多支持 ${ADMIN_BATCH_LIMIT} 条`);
      return;
    }
    const ids = selectedItems.map((item) => item.id);
    setPendingConfirm(
      mode === "delete"
        ? { type: "delete-batch", items: selectedItems, ids }
        : {
            type: "status-batch",
            items: selectedItems,
            ids,
            status: (mode === "restrict" ? restrictStatus : "NORMAL") as S,
          },
    );
  };

  return {
    selectedCount: selectedItems.length,
    isBusy: singleStatusMutation.isPending || confirmMutation.isPending,
    confirmSubmitting: confirmMutation.isPending,
    pendingConfirm,
    clearConfirm: () => setPendingConfirm(null),
    toggleSingleStatus: (item: T, targetStatus: S) =>
      singleStatusMutation.mutate({ id: item.id, targetStatus }),
    requestSingleDelete: (item: T) =>
      setPendingConfirm({ type: "delete-single", item }),
    requestBatch,
    executeConfirm: () => {
      if (pendingConfirm) confirmMutation.mutate(pendingConfirm);
    },
  };
}
