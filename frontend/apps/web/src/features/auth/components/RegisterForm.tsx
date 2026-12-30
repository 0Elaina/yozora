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
import { AlertCircle, Loader2, Mail, Sparkles } from "lucide-react";
import { type ReactNode, useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { webAuthApi, webAuthStore, webQueryClient } from "@/lib/client";
import { EmailCodeField } from "./EmailCodeField";
import { PasswordStrengthBar } from "./PasswordStrengthBar";

export interface RegisterFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
  footer?: ReactNode;
}

/** 解耦的用户邮箱注册表单（用户名由服务端自动分配） */
export function RegisterForm({ onSuccess, footer }: RegisterFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<RegisterFormValues>({
    resolver: zodResolver(registerFormSchema),
    defaultValues: {
      email: "",
      code: "",
      nickname: "",
      password: "",
      confirmPassword: "",
    },
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (email: string) =>
      webAuthApi.sendEmailCode({ email, purpose: "REGISTER" }),
  });

  const registerMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: RegisterFormValues) =>
      webAuthApi.register({
        email: values.email,
        code: values.code,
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
          field === "email" ||
          field === "code" ||
          field === "nickname" ||
          field === "password"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "注册失败"));
      }
    },
  });

  const handleSendCode = async (): Promise<boolean> => {
    setFormError(null);
    const valid = await form.trigger("email");
    if (!valid) return false;
    try {
      await sendCodeMutation.mutateAsync(form.getValues("email").trim());
      toast.success("验证码已发送，请查收邮箱");
      return true;
    } catch (error) {
      setFormError(getErrorMessage(error, "验证码发送失败"));
      return false;
    }
  };

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    registerMutation.mutate(values);
  });

  const passwordValue = form.watch("password");

  return (
    <form onSubmit={handleSubmit} className="space-y-4" noValidate>
      {formError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <Label htmlFor="web-register-email">邮箱</Label>
        <div className="relative flex items-center">
          <Mail className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
          <Input
            id="web-register-email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            aria-invalid={Boolean(form.formState.errors.email)}
            className="h-10 pl-9"
            {...form.register("email")}
          />
        </div>
        {form.formState.errors.email && (
          <p className="text-xs text-destructive">
            {form.formState.errors.email.message}
          </p>
        )}
      </div>

      <EmailCodeField
        id="web-register-code"
        error={form.formState.errors.code?.message}
        inputProps={form.register("code")}
        sending={sendCodeMutation.isPending}
        disabled={registerMutation.isPending}
        onSendCode={handleSendCode}
      />

      <div className="space-y-1.5">
        <div className="flex items-center justify-between">
          <Label htmlFor="web-register-nickname">昵称</Label>
          <span className="text-xs text-muted-foreground">选填</span>
        </div>
        <div className="relative flex items-center">
          <Sparkles className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
          <Input
            id="web-register-nickname"
            placeholder="默认取邮箱前缀"
            aria-invalid={Boolean(form.formState.errors.nickname)}
            className="h-10 pl-9"
            {...form.register("nickname")}
          />
        </div>
        {form.formState.errors.nickname && (
          <p className="text-xs text-destructive">
            {form.formState.errors.nickname.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="web-register-password">密码</Label>
        <PasswordInput
          id="web-register-password"
          autoComplete="new-password"
          placeholder="至少 8 位英文、数字或符号"
          aria-invalid={Boolean(form.formState.errors.password)}
          className="h-10"
          {...form.register("password")}
        />
        <PasswordStrengthBar password={passwordValue} />
        {form.formState.errors.password && (
          <p className="text-xs text-destructive">
            {form.formState.errors.password.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor="web-register-confirm">确认密码</Label>
        <PasswordInput
          id="web-register-confirm"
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

      <Button
        type="submit"
        disabled={registerMutation.isPending}
        className="mt-2 h-10 w-full"
      >
        {registerMutation.isPending && (
          <Loader2 className="mr-2 size-4 animate-spin" />
        )}
        注册并登录
      </Button>

      {footer}
    </form>
  );
}
