import { useMutation } from "@tanstack/react-query";
import { getErrorMessage, type SecurityReauthParams } from "@yozora/shared";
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
import { Loader2 } from "lucide-react";
import { type FormEvent, useEffect, useState } from "react";
import { toast } from "sonner";
import { EmailCodeField } from "@/features/auth/components/EmailCodeField";
import { webUserApi } from "@/lib/client";

export interface SecurityReauthDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description: string;
  confirmLabel: string;
  confirmVariant?: "default" | "destructive";
  hasPassword: boolean;
  currentEmail: string | null;
  pending: boolean;
  errorMessage: string | null;
  onClearError: () => void;
  onConfirm: (reauth: SecurityReauthParams) => void;
}

/** 敏感操作通用身份核验弹窗：有密码验当前密码，无密码验当前绑定邮箱 6 位安全验证码 */
export function SecurityReauthDialog({
  open,
  onOpenChange,
  title,
  description,
  confirmLabel,
  confirmVariant = "default",
  hasPassword,
  currentEmail,
  pending,
  errorMessage,
  onClearError,
  onConfirm,
}: SecurityReauthDialogProps) {
  const [password, setPassword] = useState("");
  const [verificationCode, setVerificationCode] = useState("");
  const [localError, setLocalError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) {
      setPassword("");
      setVerificationCode("");
      setLocalError(null);
    }
  }, [open]);

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: () => webUserApi.sendSecurityVerificationCode(),
  });

  const handleSendCode = async (): Promise<boolean> => {
    setLocalError(null);
    onClearError();
    try {
      await sendCodeMutation.mutateAsync();
      toast.success("安全验证码已发送至当前绑定邮箱，请查收");
      return true;
    } catch (error) {
      setLocalError(getErrorMessage(error, "发送安全验证码失败"));
      return false;
    }
  };

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    setLocalError(null);
    onClearError();

    if (hasPassword) {
      if (!password.trim()) {
        setLocalError("请输入当前登录密码");
        return;
      }
      onConfirm({ currentPassword: password });
      return;
    }

    const trimmedCode = verificationCode.trim();
    if (!/^\d{6}$/.test(trimmedCode)) {
      setLocalError("请输入 6 位数字安全验证码");
      return;
    }
    onConfirm({ verificationCode: trimmedCode });
  };

  const activeError = localError ?? errorMessage;

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && pending) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <form onSubmit={handleSubmit} className="space-y-4">
          {hasPassword ? (
            <div className="space-y-2">
              <Label htmlFor="security-reauth-password">当前登录密码</Label>
              <PasswordInput
                id="security-reauth-password"
                autoComplete="current-password"
                placeholder="请输入当前账号密码"
                value={password}
                disabled={pending}
                onChange={(event) => {
                  setPassword(event.target.value);
                  setLocalError(null);
                  onClearError();
                }}
              />
              {activeError && (
                <p className="text-xs text-destructive">{activeError}</p>
              )}
            </div>
          ) : (
            <div className="space-y-2">
              {currentEmail && (
                <p className="text-xs text-muted-foreground">
                  将向当前绑定邮箱{" "}
                  <span className="font-mono text-foreground">
                    {currentEmail}
                  </span>{" "}
                  发送 6 位安全验证码
                </p>
              )}
              <EmailCodeField
                id="security-reauth-code"
                label="当前邮箱安全验证码"
                error={activeError ?? undefined}
                inputProps={{
                  value: verificationCode,
                  onChange: (event) => {
                    setVerificationCode(event.target.value);
                    setLocalError(null);
                    onClearError();
                  },
                }}
                sending={sendCodeMutation.isPending}
                disabled={pending}
                onSendCode={handleSendCode}
              />
            </div>
          )}

          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              disabled={pending}
              onClick={() => onOpenChange(false)}
            >
              取消
            </Button>
            <Button type="submit" variant={confirmVariant} disabled={pending}>
              {pending && <Loader2 className="mr-2 size-4 animate-spin" />}
              {confirmLabel}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
