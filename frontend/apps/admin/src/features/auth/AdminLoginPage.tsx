import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  applyApiFieldErrors,
  getErrorMessage,
  type LoginFormValues,
  loginFormSchema,
  sanitizeRedirectPath,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { AlertCircle, Loader2 } from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { adminAuthApi, adminAuthStore, adminQueryClient } from "@/lib/client";

export function AdminLoginPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectTarget = sanitizeRedirectPath(
    searchParams.get("redirect"),
    "/",
  );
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
    mutationFn: (values: LoginFormValues) => adminAuthApi.login(values),
    onSuccess(payload) {
      setFormError(null);
      adminAuthStore.getState().setSession(payload);
      adminQueryClient.clear();
      toast.success("登录成功");
      navigate(redirectTarget, { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "username" || field === "password") {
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
    <div className="yozora-grid-bg relative flex min-h-screen flex-col justify-between overflow-hidden bg-background p-6 text-foreground">
      <div className="pointer-events-none fixed inset-0 flex items-center justify-center">
        <div className="size-[460px] rounded-full bg-primary/12 blur-[100px]" />
      </div>

      <div className="relative z-10 flex justify-end">
        <ThemeToggle />
      </div>

      <motion.div
        initial={{ opacity: 0, y: 14, scale: 0.985 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.3, ease: [0.22, 1, 0.36, 1] }}
        className="relative z-10 mx-auto my-auto flex w-full max-w-[396px] flex-col items-center py-10"
      >
        <div className="mb-7">
          <BrandLogo badge="Admin" />
        </div>

        <div className="yozora-surface relative w-full overflow-hidden rounded-2xl border border-border/85 p-7 sm:p-8">
          <div className="pointer-events-none absolute inset-x-8 top-0 h-px bg-linear-to-r from-transparent via-primary/70 to-transparent" />
          <h1 className="mb-6 font-display text-xl font-semibold tracking-tight text-foreground">
            管理员登录
          </h1>

          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            {formError && (
              <Alert variant="destructive">
                <AlertCircle className="size-4" />
                <AlertDescription>{formError}</AlertDescription>
              </Alert>
            )}

            <div className="space-y-1.5">
              <Label htmlFor="admin-login-username">用户名</Label>
              <Input
                id="admin-login-username"
                autoComplete="username"
                aria-invalid={Boolean(form.formState.errors.username)}
                {...form.register("username")}
              />
              {form.formState.errors.username && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.username.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="admin-login-password">密码</Label>
              <PasswordInput
                id="admin-login-password"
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
        </div>
      </motion.div>

      <div className="h-6" />
    </div>
  );
}
