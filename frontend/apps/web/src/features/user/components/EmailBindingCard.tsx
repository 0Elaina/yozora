import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  getErrorMessage,
  type UpdateEmailFormValues,
  type UserProfile,
  updateEmailFormSchema,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { AlertCircle, Loader2, Mail } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { EmailCodeField } from "@/features/auth/components/EmailCodeField";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

export function EmailBindingCard() {
  const account = useWebAuth((state) => state.account);
  const currentEmail = account?.email ?? null;
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<UpdateEmailFormValues>({
    resolver: zodResolver(updateEmailFormSchema),
    defaultValues: {
      email: "",
      code: "",
    },
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (email: string) => webUserApi.sendBindEmailCode(email),
  });

  const updateEmailMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: UpdateEmailFormValues) => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      const normalizedEmail = values.email.trim().toLowerCase();
      await webUserApi.updateEmail({
        email: normalizedEmail,
        code: values.code.trim(),
      });
      return { ownerAccountId, normalizedEmail };
    },
    onSuccess({ ownerAccountId, normalizedEmail }) {
      setFormError(null);
      form.reset({ email: "", code: "" });
      const current = webAuthStore.getState().account;
      if (current && current.id === ownerAccountId) {
        webAuthStore.getState().setAccount({
          ...current,
          email: normalizedEmail,
        });
      }
      if (ownerAccountId) {
        webQueryClient.setQueryData<UserProfile>(
          ["web", "user", "me", ownerAccountId],
          (prev) => (prev ? { ...prev, email: normalizedEmail } : prev),
        );
      }
      void webQueryClient.invalidateQueries({ queryKey: ["web", "user"] });
      toast.success(currentEmail ? "绑定邮箱已更换" : "邮箱绑定成功");
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "email" || field === "code") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "更新邮箱失败"));
      }
    },
  });

  const handleSendCode = async (): Promise<boolean> => {
    setFormError(null);
    const valid = await form.trigger("email");
    if (!valid) return false;
    try {
      await sendCodeMutation.mutateAsync(form.getValues("email").trim());
      toast.success("验证码已发送至新邮箱，请查收");
      return true;
    } catch (error) {
      setFormError(getErrorMessage(error, "验证码发送失败"));
      return false;
    }
  };

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    updateEmailMutation.mutate(values);
  });

  return (
    <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-8">
      <div>
        <h2 className="font-display text-xl font-semibold tracking-tight">
          {currentEmail ? "绑定邮箱" : "绑定登录邮箱"}
        </h2>
        <p className="mt-1 text-sm text-muted-foreground">
          用于邮箱验证码登录与找回密码
        </p>
      </div>

      <div className="flex max-w-md items-center gap-2.5 rounded-xl border border-border/70 bg-muted/40 px-3.5 py-2.5 text-sm">
        <Mail className="size-4 shrink-0 text-muted-foreground" />
        <span className="text-muted-foreground">当前邮箱：</span>
        <span className="truncate font-mono text-foreground">
          {currentEmail ?? "未绑定"}
        </span>
      </div>

      <form onSubmit={handleSubmit} className="max-w-md space-y-4" noValidate>
        {formError && (
          <Alert variant="destructive">
            <AlertCircle className="size-4" />
            <AlertDescription>{formError}</AlertDescription>
          </Alert>
        )}

        <div className="space-y-1.5">
          <Label htmlFor="web-bind-email">
            {currentEmail ? "新邮箱地址" : "邮箱地址"}
          </Label>
          <Input
            id="web-bind-email"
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
          id="web-bind-email-code"
          label="新邮箱验证码"
          error={form.formState.errors.code?.message}
          inputProps={form.register("code")}
          sending={sendCodeMutation.isPending}
          disabled={updateEmailMutation.isPending}
          onSendCode={handleSendCode}
        />

        <div className="pt-1">
          <Button type="submit" disabled={updateEmailMutation.isPending}>
            {updateEmailMutation.isPending && (
              <Loader2 className="mr-2 size-4 animate-spin" />
            )}
            {currentEmail ? "更换邮箱" : "绑定邮箱"}
          </Button>
        </div>
      </form>
    </section>
  );
}
