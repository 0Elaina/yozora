import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AuthTokenPayload,
  applyApiFieldErrors,
  type EmailCodeLoginFormValues,
  getErrorMessage,
  type WebLoginFormValues,
  webLoginFormSchema,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import {
  Tabs,
  TabsContent,
  TabsList,
  TabsTrigger,
} from "@yozora/ui/components/tabs";
import { AlertCircle, KeyRound, Loader2, Mail, User } from "lucide-react";
import { motion } from "motion/react";
import { type ReactNode, useRef, useState } from "react";
import { useForm } from "react-hook-form";
import { Link } from "react-router";
import { webAuthApi, webAuthStore, webQueryClient } from "@/lib/client";
import { EmailCodeLoginForm } from "./EmailCodeLoginForm";

export interface LoginFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
  footer?: ReactNode;
}

type LoginMode = "password" | "email-code";
type LoginMutationInput =
  | { mode: "password"; values: WebLoginFormValues; seq: number }
  | { mode: "email-code"; values: EmailCodeLoginFormValues; seq: number };

/** 解耦的用户双模式登录表单：统一托管请求与锁态，防止并发切 Tab 提交覆盖会话 */
export function LoginForm({ onSuccess, footer }: LoginFormProps) {
  const [mode, setMode] = useState<LoginMode>("password");
  const [formError, setFormError] = useState<string | null>(null);
  const requestSeqRef = useRef(0);

  const form = useForm<WebLoginFormValues>({
    resolver: zodResolver(webLoginFormSchema),
    defaultValues: {
      identifier: "",
      password: "",
    },
  });

  const loginMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (input: LoginMutationInput) => {
      const payload =
        input.mode === "password"
          ? await webAuthApi.login(input.values)
          : await webAuthApi.loginByEmailCode(input.values);
      return { payload, seq: input.seq };
    },
    onSuccess({ payload, seq }) {
      if (seq !== requestSeqRef.current) return;
      setFormError(null);
      webAuthStore.getState().setSession(payload);
      void webQueryClient.invalidateQueries();
      onSuccess?.(payload);
    },
  });

  const submitting = loginMutation.isPending;

  const handlePasswordSubmit = form.handleSubmit(async (values) => {
    if (submitting) return;
    setFormError(null);
    const seq = ++requestSeqRef.current;
    try {
      await loginMutation.mutateAsync({ mode: "password", values, seq });
    } catch (error) {
      if (seq !== requestSeqRef.current) return;
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "identifier" || field === "password") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "登录失败"));
      }
    }
  });

  const handleEmailCodeSubmit = async (values: EmailCodeLoginFormValues) => {
    if (submitting) return;
    const seq = ++requestSeqRef.current;
    await loginMutation.mutateAsync({ mode: "email-code", values, seq });
  };

  return (
    <div className="space-y-4">
      <Tabs
        value={mode}
        onValueChange={(next) => {
          if (submitting) return;
          setFormError(null);
          setMode(next as LoginMode);
        }}
        className="w-full"
      >
        <TabsList className="mb-5 grid h-10 w-full grid-cols-2 rounded-xl bg-muted/60 p-1">
          <TabsTrigger
            value="password"
            disabled={submitting}
            className="gap-1.5 rounded-lg text-xs font-medium sm:text-sm"
          >
            <KeyRound className="size-3.5" />
            密码登录
          </TabsTrigger>
          <TabsTrigger
            value="email-code"
            disabled={submitting}
            className="gap-1.5 rounded-lg text-xs font-medium sm:text-sm"
          >
            <Mail className="size-3.5" />
            邮箱验证码
          </TabsTrigger>
        </TabsList>

        <TabsContent value="password" className="mt-0">
          <motion.form
            key="password-form"
            initial={{ opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.18 }}
            onSubmit={handlePasswordSubmit}
            className="space-y-4"
            noValidate
          >
            {formError && (
              <Alert variant="destructive">
                <AlertCircle className="size-4" />
                <AlertDescription>{formError}</AlertDescription>
              </Alert>
            )}

            <div className="space-y-1.5">
              <Label htmlFor="web-login-identifier">邮箱或用户名</Label>
              <div className="relative flex items-center">
                <User className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
                <Input
                  id="web-login-identifier"
                  autoComplete="username"
                  placeholder="输入邮箱或用户名"
                  disabled={submitting}
                  aria-invalid={Boolean(form.formState.errors.identifier)}
                  className="h-10 pl-9"
                  {...form.register("identifier")}
                />
              </div>
              {form.formState.errors.identifier && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.identifier.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <Label htmlFor="web-login-password">密码</Label>
                <Link
                  to="/forgot-password"
                  className="text-xs text-muted-foreground underline-offset-4 transition-colors hover:text-primary hover:underline"
                >
                  忘记密码？
                </Link>
              </div>
              <PasswordInput
                id="web-login-password"
                autoComplete="current-password"
                disabled={submitting}
                aria-invalid={Boolean(form.formState.errors.password)}
                className="h-10"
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
              disabled={submitting}
              className="mt-2 h-10 w-full"
            >
              {submitting && <Loader2 className="mr-2 size-4 animate-spin" />}
              登录
            </Button>
          </motion.form>
        </TabsContent>

        <TabsContent value="email-code" className="mt-0">
          <motion.div
            key="email-code-form"
            initial={{ opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.18 }}
          >
            <EmailCodeLoginForm
              submitting={submitting}
              onSubmit={handleEmailCodeSubmit}
            />
          </motion.div>
        </TabsContent>
      </Tabs>

      {footer}
    </div>
  );
}
