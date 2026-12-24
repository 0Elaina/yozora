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
import {
  AlertCircle,
  Cookie,
  Fingerprint,
  Loader2,
  ShieldCheck,
} from "lucide-react";
import { motion } from "motion/react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { adminAuthApi, adminAuthStore, adminQueryClient } from "@/lib/client";

const SECURITY_SPECS = [
  { icon: ShieldCheck, label: "ADMIN 端账号体系硬隔离" },
  { icon: Cookie, label: "HttpOnly Cookie 刷新令牌轮转" },
  { icon: Fingerprint, label: "全链路 X-Request-Id 请求追踪" },
] as const;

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
      toast.success(`欢迎进入控制台，${payload.account.nickname}`);
      navigate(redirectTarget, { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "username" || field === "password") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setFormError(getErrorMessage(error, "管理员登录失败，请检查账号密码"));
      }
    },
  });

  const handleSubmit = form.handleSubmit((values) => {
    setFormError(null);
    loginMutation.mutate(values);
  });

  return (
    <div className="yozora-grid-bg relative flex min-h-screen flex-col justify-between bg-background p-4 sm:p-8">
      <div className="pointer-events-none fixed inset-0 bg-[radial-gradient(50%_40%_at_50%_0%,color-mix(in_oklch,var(--primary)_12%,transparent),transparent_70%)]" />

      <div className="relative flex justify-end">
        <ThemeToggle />
      </div>

      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.28, ease: "easeOut" }}
        className="relative mx-auto my-auto w-full max-w-4xl"
      >
        <div className="grid overflow-hidden rounded-2xl border border-border/85 bg-card shadow-2xl shadow-primary/8 md:grid-cols-12">
          {/* 左侧高对比深色播控身份条 */}
          <div className="relative flex flex-col justify-between overflow-hidden bg-[oklch(0.145_0.028_268)] p-8 text-[oklch(0.96_0.008_265)] md:col-span-5 md:p-9">
            <div className="pointer-events-none absolute -right-16 -bottom-16 size-52 rounded-full bg-[oklch(0.68_0.2_275/0.28)] blur-3xl" />

            <div className="relative space-y-6">
              <div className="dark">
                <BrandLogo badge="ADMIN" subtitle="STUDIO CONTROL DECK" />
              </div>

              <div className="space-y-2.5 pt-2">
                <p className="font-mono text-[11px] tracking-[0.2em] text-[oklch(0.76_0.14_212)] uppercase">
                  INTERNAL OPERATIONS
                </p>
                <h1 className="font-display text-2xl leading-snug font-bold tracking-tight">
                  Yozora 内容与社区
                  <br />
                  治理控制台
                </h1>
                <p className="text-xs leading-relaxed text-[oklch(0.72_0.024_268)]">
                  用于番剧资料编排、Bangumi
                  外源同步、视频分片转码、社区内容治理与搜索引擎运维。
                </p>
              </div>
            </div>

            <div className="relative mt-8 space-y-2.5 border-t border-white/10 pt-6">
              {SECURITY_SPECS.map(({ icon: Icon, label }) => (
                <div
                  key={label}
                  className="flex items-center gap-2.5 text-xs text-[oklch(0.84_0.015_268)]"
                >
                  <Icon className="size-3.5 shrink-0 text-[oklch(0.76_0.14_212)]" />
                  <span>{label}</span>
                </div>
              ))}
            </div>
          </div>

          {/* 右侧登录表单 */}
          <div className="flex flex-col justify-center p-8 sm:p-10 md:col-span-7">
            <div className="mb-6 space-y-1.5">
              <h2 className="font-display text-2xl font-bold tracking-tight text-foreground">
                管理员登录
              </h2>
              <p className="text-sm text-muted-foreground">
                仅限授权管理员凭据访问，不支持自主注册
              </p>
            </div>

            <form onSubmit={handleSubmit} className="space-y-4" noValidate>
              {formError && (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" />
                  <AlertDescription>{formError}</AlertDescription>
                </Alert>
              )}

              <div className="space-y-2">
                <Label htmlFor="admin-login-username">管理员账号</Label>
                <Input
                  id="admin-login-username"
                  autoComplete="username"
                  placeholder="请输入管理员用户名"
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
                <Label htmlFor="admin-login-password">登录密码</Label>
                <PasswordInput
                  id="admin-login-password"
                  autoComplete="current-password"
                  placeholder="请输入管理员密码"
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
                className="mt-2 h-10 w-full font-medium"
              >
                {loginMutation.isPending && (
                  <Loader2 className="mr-2 size-4 animate-spin" />
                )}
                进入控制台
              </Button>
            </form>
          </div>
        </div>
      </motion.div>

      <p className="relative text-center font-mono text-[11px] tracking-wider text-muted-foreground">
        YOZORA ADMIN · RESTRICTED ACCESS
      </p>
    </div>
  );
}
