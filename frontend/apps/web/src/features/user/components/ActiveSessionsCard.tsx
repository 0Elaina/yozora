import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AuthSession,
  formatDateTime,
  parseUserAgentSummary,
} from "@yozora/shared";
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
import { Skeleton } from "@yozora/ui/components/skeleton";
import {
  Tooltip,
  TooltipContent,
  TooltipTrigger,
} from "@yozora/ui/components/tooltip";
import { LogOut, Monitor } from "lucide-react";
import { useState } from "react";
import { useNavigate } from "react-router";
import { toast } from "sonner";
import {
  useWebAuth,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

export function ActiveSessionsCard() {
  const navigate = useNavigate();
  const accountId = useWebAuth((state) => state.account?.id);
  const [pendingRevoke, setPendingRevoke] = useState<AuthSession | null>(null);

  const sessionsQuery = useQuery({
    queryKey: ["web", "auth", "sessions", accountId],
    queryFn: () => webUserApi.listSessions(),
    enabled: Boolean(accountId),
  });

  const revokeMutation = useMutation({
    mutationFn: async (session: AuthSession) => {
      const state = webAuthStore.getState();
      const snapshot = {
        accountId: state.account?.id ?? null,
        sessionEpoch: state.sessionEpoch,
      };
      await webUserApi.revokeSession(session.sessionId);
      return { session, snapshot };
    },
    onSuccess({ session, snapshot }) {
      setPendingRevoke(null);
      if (session.current) {
        const current = webAuthStore.getState();
        if (
          current.account?.id !== snapshot.accountId ||
          current.sessionEpoch !== snapshot.sessionEpoch
        ) {
          return;
        }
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

  return (
    <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-7">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3.5">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/12 text-primary">
            <Monitor className="size-5" />
          </div>
          <div className="space-y-1">
            <div className="flex flex-wrap items-center gap-2">
              <h2 className="font-display text-lg font-semibold tracking-tight">
                登录设备
              </h2>
              {sessionsQuery.data && (
                <Badge variant="secondary" className="font-mono text-[11px]">
                  {sessionsQuery.data.length} 台活跃
                </Badge>
              )}
            </div>
            <p className="text-sm text-muted-foreground">
              管理当前有效的登录会话，可随时远程下线异常设备
            </p>
          </div>
        </div>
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
    </section>
  );
}
