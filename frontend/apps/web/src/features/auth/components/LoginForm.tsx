import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AuthTokenPayload,
  applyApiFieldErrors,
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
import { AlertCircle, Loader2 } from "lucide-react";
import { type ReactNode, useState } from "react";
import { useForm } from "react-hook-form";
import { Link } from "react-router";
import { webAuthApi, webAuthStore, webQueryClient } from "@/lib/client";
import { EmailCodeLoginForm } from "./EmailCodeLoginForm";

export interface LoginFormProps {
  onSuccess?: (payload: AuthTokenPayload) => void;
  footer?: ReactNode;
}

/** 解耦的用户双模式登录表单（支持邮箱/用户名密码登录与邮箱验证码登录） */
export function LoginForm({ onSuccess, footer }: LoginFormProps) {
  const [formError, setFormError] = useState<string | null>(null);

  const form = useForm<WebLoginFormValues>({
    resolver: zodResolver(webLoginFormSchema),
    defaultValues: {
      identifier: "",
      password: "",
    },
  });

  const loginMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: WebLoginFormValues) => webAuthApi.login(values),
    onSuccess(payload) {
      setFormError(null);
      webAuthStore.getState().setSession(payload);
      void webQueryClient.invalidateQueries();
      onSuccess?.(payload);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "identifier" || field === "password") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "登录失败"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    loginMutation.mutate(values);
  });

  return (
    <div className="space-y-4">
      <Tabs defaultValue="password" className="w-full">
        <TabsList className="mb-4 grid w-full grid-cols-2">
          <TabsTrigger value="password">密码登录</TabsTrigger>
          <TabsTrigger value="email-code">邮箱验证码</TabsTrigger>
        </TabsList>

        <TabsContent value="password" className="mt-0">
          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            {formError && (
              <Alert variant="destructive">
                <AlertCircle className="size-4" />
                <AlertDescription>{formError}</AlertDescription>
              </Alert>
            )}

            <div className="space-y-1.5">
              <Label htmlFor="web-login-identifier">邮箱或用户名</Label>
              <Input
                id="web-login-identifier"
                autoComplete="username"
                placeholder="输入邮箱或用户名"
                aria-invalid={Boolean(form.formState.errors.identifier)}
                {...form.register("identifier")}
              />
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
                  className="text-xs text-muted-foreground underline-offset-4 hover:text-primary hover:underline"
                >
                  忘记密码？
                </Link>
              </div>
              <PasswordInput
                id="web-login-password"
                autoComplete="current-password"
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
              className="mt-2 h-10 w-full"
            >
              {loginMutation.isPending && (
                <Loader2 className="mr-2 size-4 animate-spin" />
              )}
              登录
            </Button>
          </form>
        </TabsContent>

        <TabsContent value="email-code" className="mt-0">
          <EmailCodeLoginForm onSuccess={onSuccess} />
        </TabsContent>
      </Tabs>

      {footer}
    </div>
  );
}
