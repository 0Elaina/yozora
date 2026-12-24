import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AuthTokenPayload,
  applyApiFieldErrors,
  getErrorMessage,
  type LoginFormValues,
  loginFormSchema,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, Loader2 } from "lucide-react";
import { type ReactNode, useState } from "react";
import { useForm } from "react-hook-form";
import { webAuthApi, webAuthStore, webQueryClient } from "@/lib/client";

export interface LoginFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
  footer?: ReactNode;
}

/** 解耦的用户登录表单，支持独立页面与后续弹窗场景直接复用 */
export function LoginForm({ onSuccess, footer }: LoginFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<LoginFormValues>({
    resolver: zodResolver(loginFormSchema),
    defaultValues: {
      username: "",
      password: "",
    },
  });

  const loginMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: LoginFormValues) => webAuthApi.login(values),
    onSuccess(payload) {
      setFormError(null);
      webAuthStore.getState().setSession(payload);
      void webQueryClient.invalidateQueries();
      onSuccess?.(payload);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "username" || field === "password") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "登录失败，请检查用户名与密码"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    loginMutation.mutate(values);
  });

  return (
    <form onSubmit={handleSubmit} className="space-y-4" noValidate>
      {formError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-2">
        <Label htmlFor="web-login-username">用户名</Label>
        <Input
          id="web-login-username"
          autoComplete="username"
          placeholder="请输入用户名"
          aria-invalid={Boolean(form.formState.errors.username)}
          {...form.register("username")}
        />
        {form.formState.errors.username && (
          <p className="text-xs text-destructive">
            {form.formState.errors.username.message}
          </p>
        )}
      </div>

      <div className="space-y-2">
        <Label htmlFor="web-login-password">密码</Label>
        <PasswordInput
          id="web-login-password"
          autoComplete="current-password"
          placeholder="请输入登录密码"
          aria-invalid={Boolean(form.formState.errors.password)}
          {...form.register("password")}
        />
        {form.formState.errors.password && (
          <p className="text-xs text-destructive">
            {form.formState.errors.password.message}
          </p>
        )}
      </div>

      <Button
        type="submit"
        disabled={loginMutation.isPending}
        className="mt-2 h-10 w-full font-medium"
      >
        {loginMutation.isPending && (
          <Loader2 className="mr-2 size-4 animate-spin" />
        )}
        登录夜空
      </Button>

      {footer}
    </form>
  );
}
