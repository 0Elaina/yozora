import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AuthTokenPayload,
  applyApiFieldErrors,
  getErrorMessage,
  type RegisterFormValues,
  registerFormSchema,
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

export interface RegisterFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
  footer?: ReactNode;
}

/** 解耦的用户注册表单，校验规则与后端 02-auth-api.md 保持一致 */
export function RegisterForm({ onSuccess, footer }: RegisterFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<RegisterFormValues>({
    resolver: zodResolver(registerFormSchema),
    defaultValues: {
      username: "",
      nickname: "",
      password: "",
      confirmPassword: "",
    },
  });

  const registerMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: RegisterFormValues) =>
      webAuthApi.register({
        username: values.username,
        password: values.password,
        nickname: values.nickname || undefined,
      }),
    onSuccess(payload) {
      setFormError(null);
      webAuthStore.getState().setSession(payload);
      void webQueryClient.invalidateQueries();
      onSuccess?.(payload);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (
          field === "username" ||
          field === "nickname" ||
          field === "password"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "注册失败，请检查填写信息"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    registerMutation.mutate(values);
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
        <Label htmlFor="web-register-username">用户名</Label>
        <Input
          id="web-register-username"
          autoComplete="username"
          placeholder="3~40 位字母、数字、下划线或连字符"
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
        <div className="flex items-center justify-between">
          <Label htmlFor="web-register-nickname">展示昵称</Label>
          <span className="text-xs text-muted-foreground">选填</span>
        </div>
        <Input
          id="web-register-nickname"
          placeholder="留空将默认使用用户名"
          aria-invalid={Boolean(form.formState.errors.nickname)}
          {...form.register("nickname")}
        />
        {form.formState.errors.nickname && (
          <p className="text-xs text-destructive">
            {form.formState.errors.nickname.message}
          </p>
        )}
      </div>

      <div className="space-y-2">
        <Label htmlFor="web-register-password">登录密码</Label>
        <PasswordInput
          id="web-register-password"
          autoComplete="new-password"
          placeholder="8~64 位可见英文、数字或符号"
          aria-invalid={Boolean(form.formState.errors.password)}
          {...form.register("password")}
        />
        {form.formState.errors.password && (
          <p className="text-xs text-destructive">
            {form.formState.errors.password.message}
          </p>
        )}
      </div>

      <div className="space-y-2">
        <Label htmlFor="web-register-confirm">确认密码</Label>
        <PasswordInput
          id="web-register-confirm"
          autoComplete="new-password"
          placeholder="请再次输入密码"
          aria-invalid={Boolean(form.formState.errors.confirmPassword)}
          {...form.register("confirmPassword")}
        />
        {form.formState.errors.confirmPassword && (
          <p className="text-xs text-destructive">
            {form.formState.errors.confirmPassword.message}
          </p>
        )}
      </div>

      <Button
        type="submit"
        disabled={registerMutation.isPending}
        className="mt-2 h-10 w-full font-medium"
      >
        {registerMutation.isPending && (
          <Loader2 className="mr-2 size-4 animate-spin" />
        )}
        创建账号并登录
      </Button>

      {footer}
    </form>
  );
}
