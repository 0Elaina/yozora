import type { ManageableAccountStatus } from "@yozora/shared";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@yozora/ui/components/alert-dialog";

export interface PendingStatusAction {
  mode: "single" | "batch";
  userIds: string[];
  label: string;
  targetStatus: ManageableAccountStatus;
}

export interface UserStatusConfirmDialogProps {
  action: PendingStatusAction | null;
  submitting: boolean;
  onClose: () => void;
  onConfirm: (action: PendingStatusAction) => void;
}

export function UserStatusConfirmDialog({
  action,
  submitting,
  onClose,
  onConfirm,
}: UserStatusConfirmDialogProps) {
  return (
    <AlertDialog
      open={Boolean(action)}
      onOpenChange={(open) => {
        if (!open && !submitting) {
          onClose();
        }
      }}
    >
      <AlertDialogContent>
        <AlertDialogHeader>
          <AlertDialogTitle>
            {action?.targetStatus === "BANNED"
              ? `确认封禁 ${action.label}？`
              : `确认恢复 ${action?.label ?? ""} 为正常状态？`}
          </AlertDialogTitle>
          <AlertDialogDescription>
            {action?.targetStatus === "BANNED"
              ? "封禁后将立即吊销目标账号的全部活跃登录会话，无法继续登录或刷新令牌。"
              : "恢复正常后该用户可重新登录使用平台功能。"}
          </AlertDialogDescription>
        </AlertDialogHeader>
        <AlertDialogFooter>
          <AlertDialogCancel disabled={submitting}>取消</AlertDialogCancel>
          <AlertDialogAction
            disabled={submitting}
            onClick={() => {
              if (action) {
                onConfirm(action);
              }
            }}
          >
            确认
          </AlertDialogAction>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  );
}
