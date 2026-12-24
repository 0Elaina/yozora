import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  type ChangePasswordFormValues,
  changePasswordFormSchema,
  getErrorMessage,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, KeyRound, Loader2 } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { adminAuthApi, adminAuthStore, adminQueryClient } from "@/lib/client";

export interface ChangePasswordDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

/** 管理员自助改密弹窗：成功后后端全量吊销会话，前端清态并回到登录页 */
export function ChangePasswordDialog({
  open,
  onOpenChange,
}: ChangePasswordDialogProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<ChangePasswordFormValues>({
    resolver: zodResolver(changePasswordFormSchema),
    defaultValues: {
      currentPassword: "",
      newPassword: "",
      confirmPassword: "",
    },
  });

  const handleOpenChange = (nextOpen: boolean) => {
    if (!nextOpen) {
      form.reset();
      setFormError(null);
    }
    onOpenChange(nextOpen);
  };

  const mutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: ChangePasswordFormValues) =>
      adminAuthApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      }),
    onSuccess() {
      toast.success("密码已更新，全部会话已失效，请重新登录");
      handleOpenChange(false);
      adminAuthStore.getState().clearSession(true);
      adminQueryClient.clear();
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "currentPassword" || field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "修改密码失败，请检查当前密码"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    mutation.mutate(values);
  });

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2 font-display">
            <KeyRound className="size-4 text-primary" />
            修改管理员密码
          </DialogTitle>
          <DialogDescription>
            修改成功后将自动吊销当前账号的所有活跃登录会话，需要使用新密码重新登录。
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={handleSubmit} className="space-y-4 pt-1" noValidate>
          {formError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" />
              <AlertDescription>{formError}</AlertDescription>
            </Alert>
          )}

          <div className="space-y-2">
            <Label htmlFor="admin-current-password">当前密码</Label>
            <PasswordInput
              id="admin-current-password"
              autoComplete="current-password"
              placeholder="请输入当前登录密码"
              aria-invalid={Boolean(form.formState.errors.currentPassword)}
              {...form.register("currentPassword")}
            />
            {form.formState.errors.currentPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.currentPassword.message}
              </p>
            )}
          </div>

          <div className="space-y-2">
            <Label htmlFor="admin-new-password">新密码</Label>
            <PasswordInput
              id="admin-new-password"
              autoComplete="new-password"
              placeholder="8~64 位可见英文、数字或符号"
              aria-invalid={Boolean(form.formState.errors.newPassword)}
              {...form.register("newPassword")}
            />
            {form.formState.errors.newPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.newPassword.message}
              </p>
            )}
          </div>

          <div className="space-y-2">
            <Label htmlFor="admin-confirm-password">确认新密码</Label>
            <PasswordInput
              id="admin-confirm-password"
              autoComplete="new-password"
              placeholder="请再次输入新密码"
              aria-invalid={Boolean(form.formState.errors.confirmPassword)}
              {...form.register("confirmPassword")}
            />
            {form.formState.errors.confirmPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.confirmPassword.message}
              </p>
            )}
          </div>

          <DialogFooter className="pt-2">
            <Button
              type="button"
              variant="outline"
              onClick={() => handleOpenChange(false)}
            >
              取消
            </Button>
            <Button type="submit" disabled={mutation.isPending}>
              {mutation.isPending && (
                <Loader2 className="mr-2 size-4 animate-spin" />
              )}
              确认修改
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
