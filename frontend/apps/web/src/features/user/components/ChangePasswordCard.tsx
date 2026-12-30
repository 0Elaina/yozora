import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  type ChangePasswordFormValues,
  changePasswordFormSchema,
  getErrorMessage,
  type SetInitialPasswordFormValues,
  setInitialPasswordFormSchema,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, ChevronUp, KeyRound, Loader2 } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import { EmailCodeField } from "@/features/auth/components/EmailCodeField";
import { PasswordStrengthBar } from "@/features/auth/components/PasswordStrengthBar";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

function UpdateExistingPasswordForm({ onCancel }: { onCancel: () => void }) {
  const navigate = useNavigate();
  const [passwordError, setPasswordError] = useState<string | null>(null);

  const form = useForm<ChangePasswordFormValues>({
    resolver: zodResolver(changePasswordFormSchema),
    defaultValues: {
      currentPassword: "",
      newPassword: "",
      confirmPassword: "",
    },
  });

  const passwordMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: ChangePasswordFormValues) => {
      const state = webAuthStore.getState();
      const snapshot = {
        accountId: state.account?.id ?? null,
        sessionEpoch: state.sessionEpoch,
      };
      await webUserApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      });
      return snapshot;
    },
    onSuccess(snapshot) {
      const current = webAuthStore.getState();
      if (
        current.account?.id !== snapshot.accountId ||
        current.sessionEpoch !== snapshot.sessionEpoch
      ) {
        return;
      }
      webAuthStore.getState().clearSession(true);
      webQueryClient.clear();
      toast.success("密码已修改，请重新登录");
      navigate("/login", { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "currentPassword" || field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setPasswordError(getErrorMessage(error, "修改密码失败"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setPasswordError(null);
    passwordMutation.mutate(values);
  });

  const newPasswordValue = form.watch("newPassword");

  return (
    <form
      onSubmit={handleSubmit}
      className="max-w-md space-y-4 border-t border-border/60 pt-5"
      noValidate
    >
      {passwordError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{passwordError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <Label htmlFor="web-current-password">当前密码</Label>
        <PasswordInput
          id="web-current-password"
          autoComplete="current-password"
          aria-invalid={Boolean(form.formState.errors.currentPassword)}
          className="h-10"
          {...form.register("currentPassword")}
        />
        {form.formState.errors.currentPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.currentPassword.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="web-new-password">新密码</Label>
        <PasswordInput
          id="web-new-password"
          autoComplete="new-password"
          placeholder="至少 8 位英文、数字或符号"
          aria-invalid={Boolean(form.formState.errors.newPassword)}
          className="h-10"
          {...form.register("newPassword")}
        />
        <PasswordStrengthBar password={newPasswordValue} />
        {form.formState.errors.newPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.newPassword.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="web-confirm-password">确认新密码</Label>
        <PasswordInput
          id="web-confirm-password"
          autoComplete="new-password"
          aria-invalid={Boolean(form.formState.errors.confirmPassword)}
          className="h-10"
          {...form.register("confirmPassword")}
        />
        {form.formState.errors.confirmPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.confirmPassword.message}
          </p>
        )}
      </div>

      <div className="flex items-center gap-2 pt-1">
        <Button type="submit" disabled={passwordMutation.isPending}>
          {passwordMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          确认修改
        </Button>
        <Button
          type="button"
          variant="ghost"
          disabled={passwordMutation.isPending}
          onClick={onCancel}
        >
          取消
        </Button>
      </div>
    </form>
  );
}

function SetInitialPasswordForm({ onCancel }: { onCancel: () => void }) {
  const navigate = useNavigate();
  const currentEmail = useWebAuth((state) => state.account?.email ?? null);
  const [passwordError, setPasswordError] = useState<string | null>(null);

  const form = useForm<SetInitialPasswordFormValues>({
    resolver: zodResolver(setInitialPasswordFormSchema),
    defaultValues: {
      verificationCode: "",
      newPassword: "",
      confirmPassword: "",
    },
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: () => webUserApi.sendSecurityVerificationCode(),
  });

  const passwordMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: SetInitialPasswordFormValues) => {
      const state = webAuthStore.getState();
      const snapshot = {
        accountId: state.account?.id ?? null,
        sessionEpoch: state.sessionEpoch,
      };
      await webUserApi.changePassword({
        verificationCode: values.verificationCode.trim(),
        newPassword: values.newPassword,
      });
      return snapshot;
    },
    onSuccess(snapshot) {
      const current = webAuthStore.getState();
      if (
        current.account?.id !== snapshot.accountId ||
        current.sessionEpoch !== snapshot.sessionEpoch
      ) {
        return;
      }
      webAuthStore.getState().clearSession(true);
      webQueryClient.clear();
      toast.success("登录密码已设置，请重新登录");
      navigate("/login", { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "verificationCode" || field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setPasswordError(getErrorMessage(error, "设置密码失败"));
      }
    },
  });

  const handleSendCode = async (): Promise<boolean> => {
    setPasswordError(null);
    try {
      await sendCodeMutation.mutateAsync();
      toast.success("安全验证码已发送至当前绑定邮箱，请查收");
      return true;
    } catch (error) {
      setPasswordError(getErrorMessage(error, "发送安全验证码失败"));
      return false;
    }
  };

  const handleSubmit = form.handleSubmit((values) => {
    setPasswordError(null);
    passwordMutation.mutate(values);
  });

  const newPasswordValue = form.watch("newPassword");

  return (
    <form
      onSubmit={handleSubmit}
      className="max-w-md space-y-4 border-t border-border/60 pt-5"
      noValidate
    >
      {passwordError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{passwordError}</AlertDescription>
        </Alert>
      )}

      {currentEmail && (
        <p className="text-xs text-muted-foreground">
          首次设置密码前，请先验证当前绑定邮箱{" "}
          <span className="font-mono text-foreground">{currentEmail}</span>
        </p>
      )}

      <EmailCodeField
        id="web-init-verification-code"
        label="当前邮箱安全验证码"
        error={form.formState.errors.verificationCode?.message}
        inputProps={form.register("verificationCode")}
        sending={sendCodeMutation.isPending}
        disabled={passwordMutation.isPending}
        onSendCode={handleSendCode}
      />

      <div className="space-y-1.5">
        <Label htmlFor="web-init-new-password">登录密码</Label>
        <PasswordInput
          id="web-init-new-password"
          autoComplete="new-password"
          placeholder="至少 8 位英文、数字或符号"
          aria-invalid={Boolean(form.formState.errors.newPassword)}
          className="h-10"
          {...form.register("newPassword")}
        />
        <PasswordStrengthBar password={newPasswordValue} />
        {form.formState.errors.newPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.newPassword.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="web-init-confirm-password">确认密码</Label>
        <PasswordInput
          id="web-init-confirm-password"
          autoComplete="new-password"
          aria-invalid={Boolean(form.formState.errors.confirmPassword)}
          className="h-10"
          {...form.register("confirmPassword")}
        />
        {form.formState.errors.confirmPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.confirmPassword.message}
          </p>
        )}
      </div>

      <div className="flex items-center gap-2 pt-1">
        <Button type="submit" disabled={passwordMutation.isPending}>
          {passwordMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          设置密码
        </Button>
        <Button
          type="button"
          variant="ghost"
          disabled={passwordMutation.isPending}
          onClick={onCancel}
        >
          取消
        </Button>
      </div>
    </form>
  );
}

export function ChangePasswordCard() {
  const hasPassword = useWebAuth((state) => state.account?.hasPassword ?? true);
  const [expanded, setExpanded] = useState(false);

  return (
    <section className="yozora-surface rounded-2xl p-6 sm:p-7">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex items-start gap-3.5">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/12 text-primary">
            <KeyRound className="size-5" />
          </div>
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="font-display text-lg font-semibold tracking-tight">
                登录密码
              </h2>
              {hasPassword ? (
                <Badge
                  variant="outline"
                  className="border-emerald-500/35 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400"
                >
                  已设置
                </Badge>
              ) : (
                <Badge variant="secondary">未设置</Badge>
              )}
            </div>
            <p className="text-sm text-muted-foreground">
              {hasPassword
                ? "定期更新密码有助于保护账号安全，修改后全部设备需重新登录"
                : "当前账号尚未设置密码，设置后可使用邮箱或用户名加密码登录"}
            </p>
          </div>
        </div>

        <Button
          type="button"
          variant={expanded ? "ghost" : "outline"}
          size="sm"
          onClick={() => setExpanded((prev) => !prev)}
        >
          {expanded ? (
            <>
              <ChevronUp className="mr-1 size-4" />
              收起
            </>
          ) : hasPassword ? (
            "修改密码"
          ) : (
            "设置密码"
          )}
        </Button>
      </div>

      <AnimatePresence initial={false}>
        {expanded && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: "auto" }}
            exit={{ opacity: 0, height: 0 }}
            transition={{ duration: 0.2, ease: [0.22, 1, 0.36, 1] }}
            className="overflow-hidden"
          >
            <div className="pt-5">
              {hasPassword ? (
                <UpdateExistingPasswordForm
                  onCancel={() => setExpanded(false)}
                />
              ) : (
                <SetInitialPasswordForm onCancel={() => setExpanded(false)} />
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </section>
  );
}
