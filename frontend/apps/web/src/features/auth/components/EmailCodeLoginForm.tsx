import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AuthTokenPayload,
  applyApiFieldErrors,
  type EmailCodeLoginFormValues,
  emailCodeLoginFormSchema,
  getErrorMessage,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { AlertCircle, Loader2 } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { webAuthApi, webAuthStore, webQueryClient } from "@/lib/client";
import { EmailCodeField } from "./EmailCodeField";

export interface EmailCodeLoginFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
}

/** 邮箱验证码免密登录表单 */
export function EmailCodeLoginForm({ onSuccess }: EmailCodeLoginFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<EmailCodeLoginFormValues>({
    resolver: zodResolver(emailCodeLoginFormSchema),
    defaultValues: {
      email: "",
      code: "",
    },
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (email: string) =>
      webAuthApi.sendEmailCode({ email, purpose: "LOGIN" }),
  });

  const loginMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: EmailCodeLoginFormValues) =>
      webAuthApi.loginByEmailCode(values),
    onSuccess(payload) {
      setFormError(null);
      webAuthStore.getState().setSession(payload);
      void webQueryClient.invalidateQueries();
      onSuccess?.(payload);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "email" || field === "code") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "登录失败"));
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

      <div className="space-y-1.5">
        <Label htmlFor="web-code-login-email">邮箱</Label>
        <Input
          id="web-code-login-email"
          type="email"
          autoComplete="email"
          placeholder="you@example.com"
          aria-invalid={Boolean(form.formState.errors.email)}
          {...form.register("email")}
        />
        {form.formState.errors.email && (
          <p className="text-xs text-destructive">
            {form.formState.errors.email.message}
          </p>
        )}
      </div>

      <EmailCodeField
        id="web-code-login-code"
        error={form.formState.errors.code?.message}
        inputProps={form.register("code")}
        sending={sendCodeMutation.isPending}
        disabled={loginMutation.isPending}
        onSendCode={handleSendCode}
      />

      <Button
        type="submit"
        disabled={loginMutation.isPending}
        className="mt-2 h-10 w-full"
      >
        {loginMutation.isPending && (
          <Loader2 className="mr-2 size-4 animate-spin" />
        )}
        登录
      </Button>
    </form>
  );
}
