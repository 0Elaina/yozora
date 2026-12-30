import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  type EmailCodeLoginFormValues,
  emailCodeLoginFormSchema,
  getErrorMessage,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { AlertCircle, Loader2, Mail } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { webAuthApi } from "@/lib/client";
import { EmailCodeField } from "./EmailCodeField";

export interface EmailCodeLoginFormProps {
  submitting: boolean;
  onSubmit: (values: EmailCodeLoginFormValues) => Promise<void>;
}

/** 邮箱验证码免密登录表单（提交与会话写入由父级 LoginForm 统一串行托管） */
export function EmailCodeLoginForm({
  submitting,
  onSubmit,
}: EmailCodeLoginFormProps) {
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

  const handleSubmit = form.handleSubmit(async (values) => {
    setFormError(null);
    try {
      await onSubmit(values);
    } catch (error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "email" || field === "code") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "登录失败"));
      }
    }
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
        <div className="relative flex items-center">
          <Mail className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
          <Input
            id="web-code-login-email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            disabled={submitting}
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
        id="web-code-login-code"
        error={form.formState.errors.code?.message}
        inputProps={{ ...form.register("code"), disabled: submitting }}
        sending={sendCodeMutation.isPending}
        disabled={submitting}
        onSendCode={handleSendCode}
      />

      <Button type="submit" disabled={submitting} className="mt-2 h-10 w-full">
        {submitting && <Loader2 className="mr-2 size-4 animate-spin" />}
        登录
      </Button>
    </form>
  );
}
