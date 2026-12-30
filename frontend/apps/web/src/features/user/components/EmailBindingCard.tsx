import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  createUpdateEmailFormSchema,
  getErrorMessage,
  type UpdateEmailSecurityFormValues,
  type UserProfile,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { AlertCircle, ChevronUp, Loader2, Mail } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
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

interface EmailBindingFormProps {
  currentEmail: string | null;
  hasPassword: boolean;
  onSuccess: () => void;
  onCancel: () => void;
}

function EmailBindingForm({
  currentEmail,
  hasPassword,
  onSuccess,
  onCancel,
}: EmailBindingFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<UpdateEmailSecurityFormValues>({
    resolver: zodResolver(createUpdateEmailFormSchema(hasPassword)),
    defaultValues: {
      currentPassword: "",
      verificationCode: "",
      email: "",
      code: "",
    },
  });

  const sendSecurityCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: () => webUserApi.sendSecurityVerificationCode(),
  });

  const sendCodeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (email: string) => webUserApi.sendBindEmailCode(email),
  });

  const updateEmailMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: UpdateEmailSecurityFormValues) => {
      const ownerAccountId = webAuthStore.getState().account?.id ?? null;
      const normalizedEmail = values.email.trim().toLowerCase();
      await webUserApi.updateEmail({
        email: normalizedEmail,
        code: values.code.trim(),
        ...(hasPassword && values.currentPassword
          ? { currentPassword: values.currentPassword }
          : {}),
        ...(!hasPassword && values.verificationCode
          ? { verificationCode: values.verificationCode.trim() }
          : {}),
      });
      return { ownerAccountId, normalizedEmail };
    },
    onSuccess({ ownerAccountId, normalizedEmail }) {
      setFormError(null);
      form.reset({
        currentPassword: "",
        verificationCode: "",
        email: "",
        code: "",
      });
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
      onSuccess();
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (
          field === "email" ||
          field === "code" ||
          field === "currentPassword" ||
          field === "verificationCode"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "更新邮箱失败"));
      }
    },
  });

  const handleSendSecurityCode = async (): Promise<boolean> => {
    setFormError(null);
    try {
      await sendSecurityCodeMutation.mutateAsync();
      toast.success("安全验证码已发送至当前绑定邮箱，请查收");
      return true;
    } catch (error) {
      setFormError(getErrorMessage(error, "发送安全验证码失败"));
      return false;
    }
  };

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
    <form
      onSubmit={handleSubmit}
      className="max-w-md space-y-4 border-t border-border/60 pt-5"
      noValidate
    >
      {formError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" />
          <AlertDescription>{formError}</AlertDescription>
        </Alert>
      )}

      {hasPassword ? (
        <div className="space-y-1.5">
          <Label htmlFor="web-bind-current-password">当前登录密码</Label>
          <PasswordInput
            id="web-bind-current-password"
            autoComplete="current-password"
            placeholder="输入当前密码以验证身份"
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
      ) : (
        <EmailCodeField
          id="web-bind-verification-code"
          label="当前邮箱安全验证码"
          error={form.formState.errors.verificationCode?.message}
          inputProps={form.register("verificationCode")}
          sending={sendSecurityCodeMutation.isPending}
          disabled={updateEmailMutation.isPending}
          onSendCode={handleSendSecurityCode}
        />
      )}

      <div className="space-y-1.5">
        <Label htmlFor="web-bind-email">
          {currentEmail ? "新邮箱地址" : "邮箱地址"}
        </Label>
        <div className="relative flex items-center">
          <Mail className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
          <Input
            id="web-bind-email"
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
        id="web-bind-email-code"
        label="新邮箱验证码"
        error={form.formState.errors.code?.message}
        inputProps={form.register("code")}
        sending={sendCodeMutation.isPending}
        disabled={updateEmailMutation.isPending}
        onSendCode={handleSendCode}
      />

      <div className="flex items-center gap-2 pt-1">
        <Button type="submit" disabled={updateEmailMutation.isPending}>
          {updateEmailMutation.isPending && (
            <Loader2 className="mr-2 size-4 animate-spin" />
          )}
          {currentEmail ? "确认更换" : "确认绑定"}
        </Button>
        <Button
          type="button"
          variant="ghost"
          disabled={updateEmailMutation.isPending}
          onClick={onCancel}
        >
          取消
        </Button>
      </div>
    </form>
  );
}

export function EmailBindingCard() {
  const account = useWebAuth((state) => state.account);
  const currentEmail = account?.email ?? null;
  const hasPassword = account?.hasPassword ?? true;
  const [expanded, setExpanded] = useState(false);

  return (
    <section className="yozora-surface rounded-2xl p-6 sm:p-7">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex items-start gap-3.5">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/12 text-primary">
            <Mail className="size-5" />
          </div>
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="font-display text-lg font-semibold tracking-tight">
                绑定邮箱
              </h2>
              {currentEmail ? (
                <Badge
                  variant="outline"
                  className="border-emerald-500/35 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400"
                >
                  已绑定
                </Badge>
              ) : (
                <Badge variant="secondary">未绑定</Badge>
              )}
            </div>
            <p className="text-sm text-muted-foreground">
              {currentEmail ? (
                <>
                  当前绑定{" "}
                  <span className="font-mono text-foreground">
                    {currentEmail}
                  </span>
                  ，可用于验证码登录与找回密码
                </>
              ) : (
                "绑定邮箱后可用于验证码登录与找回密码"
              )}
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
          ) : currentEmail ? (
            "更换邮箱"
          ) : (
            "立即绑定"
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
              <EmailBindingForm
                currentEmail={currentEmail}
                hasPassword={hasPassword}
                onSuccess={() => setExpanded(false)}
                onCancel={() => setExpanded(false)}
              />
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </section>
  );
}
