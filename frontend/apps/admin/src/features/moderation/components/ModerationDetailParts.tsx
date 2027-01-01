import { Button } from "@yozora/ui/components/button";
import { SheetFooter } from "@yozora/ui/components/sheet";
import { CheckCircle2, EyeOff, Filter, Trash2 } from "lucide-react";
import type { ReactNode } from "react";

/** 详情抽屉内带快捷下钻筛选按钮的元信息行 */
export function DetailFilterRow({
  label,
  children,
  actionLabel,
  onAction,
}: {
  label: string;
  children: ReactNode;
  actionLabel: string;
  onAction: () => void;
}) {
  return (
    <div className="col-span-2 space-y-1">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="flex items-center justify-between gap-2">
        <div className="min-w-0 flex-1">{children}</div>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          className="h-7 shrink-0 px-2 text-xs text-muted-foreground hover:text-primary"
          onClick={onAction}
        >
          <Filter className="mr-1 size-3" />
          {actionLabel}
        </Button>
      </dd>
    </div>
  );
}

/** 详情抽屉固定底栏（逻辑删除 + 屏蔽/恢复） */
export function ModerationDetailFooter({
  isBlocked,
  deleteLabel,
  blockLabel,
  mutating,
  onDelete,
  onToggleStatus,
}: {
  isBlocked: boolean;
  deleteLabel: string;
  blockLabel: string;
  mutating: boolean;
  onDelete: () => void;
  onToggleStatus: () => void;
}) {
  return (
    <SheetFooter className="flex-row items-center justify-between">
      <Button
        type="button"
        variant="destructive"
        size="sm"
        disabled={mutating}
        onClick={onDelete}
      >
        <Trash2 className="mr-1.5 size-4" />
        {deleteLabel}
      </Button>

      <Button
        type="button"
        variant={isBlocked ? "default" : "outline"}
        size="sm"
        disabled={mutating}
        onClick={onToggleStatus}
      >
        {isBlocked ? (
          <>
            <CheckCircle2 className="mr-1.5 size-4" />
            恢复正常
          </>
        ) : (
          <>
            <EyeOff className="mr-1.5 size-4" />
            {blockLabel}
          </>
        )}
      </Button>
    </SheetFooter>
  );
}
