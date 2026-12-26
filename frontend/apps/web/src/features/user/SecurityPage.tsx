import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AuthSession,
  applyApiFieldErrors,
  type ChangePasswordFormValues,
  changePasswordFormSchema,
  formatDateTime,
  getErrorMessage,
  parseUserAgentSummary,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@yozora/ui/components/alert-dialog";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Label } from "@yozora/ui/components/label";
import { PasswordInput } from "@yozora/ui/components/password-input";
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@yozora/ui/components/tooltip";
import { AlertCircle, Loader2, LogOut, Monitor } from "lucide-react";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

export function SecurityPage() {
  const navigate = useNavigate();
  const accountId = useWebAuth((state) => state.account?.id);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [pendingRevoke, setPendingRevoke] = useState<AuthSession | null>(null);

  const form = useForm<ChangePasswordFormValues>({
    resolver: zodResolver(changePasswordFormSchema),
    defaultValues: {
      currentPassword: "",
      newPassword: "",
      confirmPassword: "",
    },
  });

  const passwordMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (values: ChangePasswordFormValues) =>
      webUserApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      }),
    onSuccess() {
      webAuthStore.getState().clearSession(true);
      webQueryClient.clear();
      toast.success("密码已修改，请重新登录");
      navigate("/login", { replace: true });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "currentPassword" || field === "newPassword") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        setPasswordError(getErrorMessage(error, "修改密码失败"));
      }
    },
  });

  const sessionsQuery = useQuery({
    queryKey: ["web", "auth", "sessions", accountId],
    queryFn: () => webUserApi.listSessions(),
    enabled: Boolean(accountId),
  });

  const revokeMutation = useMutation({
    mutationFn: (session: AuthSession) =>
      webUserApi.revokeSession(session.sessionId),
    onSuccess(_data, session) {
      setPendingRevoke(null);
      if (session.current) {
        webAuthStore.getState().clearSession(true);
        webQueryClient.clear();
        toast.success("当前设备已下线，请重新登录");
        navigate("/login", { replace: true });
        return;
      }
      void webQueryClient.invalidateQueries({
        queryKey: ["web", "auth", "sessions"],
      });
      toast.success("已下线该设备");
    },
  });

  const handlePasswordSubmit = form.handleSubmit((values) => {
    setPasswordError(null);
    passwordMutation.mutate(values);
  });

  return (
    <div className="space-y-6">
      <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-8">
        <div>
          <h1 className="font-display text-xl font-semibold tracking-tight">
            修改密码
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            修改后全部设备需重新登录
          </p>
        </div>

        <form
          onSubmit={handlePasswordSubmit}
          className="max-w-md space-y-4"
          noValidate
        >
          {passwordError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" />
              <AlertDescription>{passwordError}</AlertDescription>
            </Alert>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="web-current-password">当前密码</Label>
            <PasswordInput
              id="web-current-password"
              autoComplete="current-password"
              aria-invalid={Boolean(form.formState.errors.currentPassword)}
              {...form.register("currentPassword")}
            />
            {form.formState.errors.currentPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.currentPassword.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="web-new-password">新密码</Label>
            <PasswordInput
              id="web-new-password"
              autoComplete="new-password"
              placeholder="至少 8 位"
              aria-invalid={Boolean(form.formState.errors.newPassword)}
              {...form.register("newPassword")}
            />
            {form.formState.errors.newPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.newPassword.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="web-confirm-password">确认新密码</Label>
            <PasswordInput
              id="web-confirm-password"
              autoComplete="new-password"
              aria-invalid={Boolean(form.formState.errors.confirmPassword)}
              {...form.register("confirmPassword")}
            />
            {form.formState.errors.confirmPassword && (
              <p className="text-xs text-destructive">
                {form.formState.errors.confirmPassword.message}
              </p>
            )}
          </div>

          <div className="pt-1">
            <Button type="submit" disabled={passwordMutation.isPending}>
              {passwordMutation.isPending && (
                <Loader2 className="mr-2 size-4 animate-spin" />
              )}
              修改密码
            </Button>
          </div>
        </form>
      </section>

      <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-8">
        <div className="flex items-center justify-between gap-3">
          <div>
            <h2 className="font-display text-lg font-semibold tracking-tight">
              登录设备
            </h2>
            <p className="mt-1 text-sm text-muted-foreground">
              管理当前有效的登录会话
            </p>
          </div>
          {sessionsQuery.data && (
            <span className="font-mono text-xs text-muted-foreground">
              {sessionsQuery.data.length} 台设备
            </span>
          )}
        </div>

        {sessionsQuery.isLoading && (
          <div className="space-y-3">
            <Skeleton className="h-18 w-full rounded-xl" />
            <Skeleton className="h-18 w-full rounded-xl" />
          </div>
        )}

        {sessionsQuery.isError && (
          <div className="flex items-center justify-between rounded-xl border border-border/70 p-4 text-sm text-muted-foreground">
            <span>加载登录设备失败</span>
            <Button
              variant="outline"
              size="sm"
              onClick={() => void sessionsQuery.refetch()}
            >
              重试
            </Button>
          </div>
        )}

        {sessionsQuery.data && sessionsQuery.data.length === 0 && (
          <p className="text-sm text-muted-foreground">暂无活跃会话</p>
        )}

        {sessionsQuery.data && sessionsQuery.data.length > 0 && (
          <ul className="divide-y divide-border/60 rounded-xl border border-border/60">
            {sessionsQuery.data.map((session) => (
              <li
                key={session.sessionId}
                className="flex flex-wrap items-center justify-between gap-4 p-4"
              >
                <div className="flex min-w-0 items-start gap-3">
                  <div className="mt-0.5 flex size-9 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                    <Monitor className="size-4" />
                  </div>
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <Tooltip>
                        <TooltipTrigger asChild>
                          <span className="cursor-default text-sm font-medium text-foreground">
                            {parseUserAgentSummary(session.userAgent)}
                          </span>
                        </TooltipTrigger>
                        {session.userAgent && (
                          <TooltipContent className="max-w-xs break-all">
                            {session.userAgent}
                          </TooltipContent>
                        )}
                      </Tooltip>
                      {session.current && (
                        <Badge variant="secondary" className="text-[11px]">
                          当前设备
                        </Badge>
                      )}
                    </div>
                    <div className="flex flex-wrap items-center gap-x-3 gap-y-0.5 text-xs text-muted-foreground">
                      <span className="font-mono">
                        IP: {session.ipAddress || "-"}
                      </span>
                      <span>登录于 {formatDateTime(session.createdAt)}</span>
                      <span>有效期至 {formatDateTime(session.expiresAt)}</span>
                    </div>
                  </div>
                </div>

                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={revokeMutation.isPending}
                  onClick={() => setPendingRevoke(session)}
                  className="shrink-0 text-muted-foreground hover:text-destructive"
                >
                  <LogOut className="mr-1.5 size-3.5" />
                  下线
                </Button>
              </li>
            ))}
          </ul>
        )}
      </section>

      <AlertDialog
        open={Boolean(pendingRevoke)}
        onOpenChange={(open) => {
          if (!open && !revokeMutation.isPending) {
            setPendingRevoke(null);
          }
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              {pendingRevoke?.current ? "下线当前设备？" : "下线该登录设备？"}
            </AlertDialogTitle>
            <AlertDialogDescription>
              {pendingRevoke?.current
                ? "下线当前设备后将立即退出登录，需要重新登录账号。"
                : "下线后该设备的刷新令牌将立即失效，需重新输入密码登录。"}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={revokeMutation.isPending}>
              取消
            </AlertDialogCancel>
            <AlertDialogAction
              disabled={revokeMutation.isPending}
              onClick={() => {
                if (pendingRevoke) {
                  revokeMutation.mutate(pendingRevoke);
                }
              }}
            >
              确认下线
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </div>
  );
}
