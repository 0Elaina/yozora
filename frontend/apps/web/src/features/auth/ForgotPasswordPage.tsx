import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  getErrorMessage,
  type ResetPasswordFormValues,
  resetPasswordFormSchema,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, Loader2, Mail } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import { webAuthApi } from "@/lib/client";
import { EmailCodeField } from "./components/EmailCodeField";
import { PasswordStrengthBar } from "./components/PasswordStrengthBar";

export function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<ResetPasswordFormValues>({
    resolver: zodResolver(resetPasswordFormSchema),
    defaultValues: {
      email: "",
      code: "",
      newPassword: "",
      confirmPassword: "",
    },
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (email: string) =>
      webAuthApi.sendEmailCode({ email, purpose: "RESET_PASSWORD" }),
  });

  const resetMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: ResetPasswordFormValues) =>
      webAuthApi.resetPassword({
        email: values.email,
        code: values.code,
        newPassword: values.newPassword,
      }),
    onSuccess() {
      toast.success("密码已重置，请使用新密码登录");
      navigate("/login", { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "email" || field === "code" || field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "重置密码失败"));
      }
    },
  });

  const handleSendCode = async (): Promise<boolean> => {
    setFormError(null);
    const valid = await form.trigger("email");
    if (!valid) return false;
    try {
      await sendCodeMutation.mutateAsync(form.getValues("email").trim());
      toast.success("若该邮箱已注册，验证码已发送，请查收");
      return true;
    } catch (error) {
      setFormError(getErrorMessage(error, "验证码发送失败"));
      return false;
    }
  };

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    resetMutation.mutate(values);
  });

  const newPasswordValue = form.watch("newPassword");

  return (
    <AuthLayout title="重置密码" description="通过绑定邮箱验证码设置新登录密码">
      <form onSubmit={handleSubmit} className="space-y-4" noValidate>
        {formError && (
          <Alert variant="destructive">
            <AlertCircle className="size-4" />
            <AlertDescription>{formError}</AlertDescription>
          </Alert>
        )}

        <div className="space-y-1.5">
          <Label htmlFor="web-reset-email">绑定邮箱</Label>
          <div className="relative flex items-center">
            <Mail className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
            <Input
              id="web-reset-email"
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
          id="web-reset-code"
          error={form.formState.errors.code?.message}
          inputProps={form.register("code")}
          sending={sendCodeMutation.isPending}
          disabled={resetMutation.isPending}
          onSendCode={handleSendCode}
        />

        <div className="space-y-1.5">
          <Label htmlFor="web-reset-new-password">新密码</Label>
          <PasswordInput
            id="web-reset-new-password"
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
          <Label htmlFor="web-reset-confirm">确认新密码</Label>
          <PasswordInput
            id="web-reset-confirm"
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
          disabled={resetMutation.isPending}
          className="mt-2 h-10 w-full"
        >
          {resetMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          重置密码
        </Button>

        <p className="pt-2 text-center text-sm text-muted-foreground">
          想起密码了？{" "}
          <Link
            to="/login"
            className="font-medium text-primary underline-offset-4 hover:underline"
          >
            返回登录
          </Link>
        </p>
      </form>
    </AuthLayout>
  );
}
