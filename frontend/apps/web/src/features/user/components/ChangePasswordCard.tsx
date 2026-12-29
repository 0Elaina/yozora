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
import { Button } from "@yozora/ui/components/button";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, Loader2 } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

function UpdateExistingPasswordForm() {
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

  return (
    <form onSubmit={handleSubmit} className="max-w-md space-y-4" noValidate>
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
          placeholder="至少 8 位"
          aria-invalid={Boolean(form.formState.errors.newPassword)}
          {...form.register("newPassword")}
        />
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
          {...form.register("confirmPassword")}
        />
        {form.formState.errors.confirmPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.confirmPassword.message}
          </p>
        )}
      </div>

      <div className="pt-1">
        <Button type="submit" disabled={passwordMutation.isPending}>
          {passwordMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          修改密码
        </Button>
      </div>
    </form>
  );
}

function SetInitialPasswordForm() {
  const navigate = useNavigate();
  const [passwordError, setPasswordError] = useState<string | null>(null);

  const form = useForm<SetInitialPasswordFormValues>({
    resolver: zodResolver(setInitialPasswordFormSchema),
    defaultValues: {
      newPassword: "",
      confirmPassword: "",
    },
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
        if (field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setPasswordError(getErrorMessage(error, "设置密码失败"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setPasswordError(null);
    passwordMutation.mutate(values);
  });

  return (
    <form onSubmit={handleSubmit} className="max-w-md space-y-4" noValidate>
      {passwordError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{passwordError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <Label htmlFor="web-init-new-password">登录密码</Label>
        <PasswordInput
          id="web-init-new-password"
          autoComplete="new-password"
          placeholder="至少 8 位"
          aria-invalid={Boolean(form.formState.errors.newPassword)}
          {...form.register("newPassword")}
        />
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
          {...form.register("confirmPassword")}
        />
        {form.formState.errors.confirmPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.confirmPassword.message}
          </p>
        )}
      </div>

      <div className="pt-1">
        <Button type="submit" disabled={passwordMutation.isPending}>
          {passwordMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          设置密码
        </Button>
      </div>
    </form>
  );
}

export function ChangePasswordCard() {
  const hasPassword = useWebAuth((state) => state.account?.hasPassword ?? true);

  return (
    <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-8">
      <div>
        <h2 className="font-display text-xl font-semibold tracking-tight">
          {hasPassword ? "修改密码" : "设置登录密码"}
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">
          {hasPassword
            ? "修改后全部设备需重新登录"
            : "当前账号尚未设置密码，设置后可使用邮箱或用户名加密码登录"}
        </p>
      </div>

      {hasPassword ? (
        <UpdateExistingPasswordForm />
      ) : (
        <SetInitialPasswordForm />
      )}
    </section>
  );
}
