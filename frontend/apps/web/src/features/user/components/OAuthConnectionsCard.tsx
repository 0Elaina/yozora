import { useMutation, useQuery } from "@tanstack/react-query";
import {
  formatDateTime,
  getErrorMessage,
  OAUTH_PROVIDER_LABELS,
  OAUTH_PROVIDERS,
  type OAuthProvider,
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
import { Link2, Loader2, Unlink } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { OAuthProviderIcon } from "@/features/auth/components/OAuthProviderIcon";
import {
  useWebAuth,
  webAuthApi,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

export function OAuthConnectionsCard() {
  const account = useWebAuth((state) => state.account);
  const [bindingProvider, setBindingProvider] = useState<OAuthProvider | null>(
    null,
  );
  const [pendingUnbind, setPendingUnbind] = useState<OAuthProvider | null>(
    null,
  );

  const providersQuery = useQuery({
    queryKey: ["web", "auth", "oauth", "providers"],
    queryFn: () => webAuthApi.listOAuthProviders(),
    staleTime: 5 * 60 * 1000,
    retry: false,
  });

  const identitiesQuery = useQuery({
    queryKey: ["web", "user", "oauth", account?.id],
    queryFn: () => webUserApi.listOAuthIdentities(),
    enabled: Boolean(account?.id),
  });

  const bindMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (provider: OAuthProvider) =>
      webUserApi.authorizeBindOAuth(provider),
    onSuccess(data) {
      window.location.assign(data.authorizeUrl);
    },
    onError(error) {
      setBindingProvider(null);
      toast.error(getErrorMessage(error, "发起第三方绑定失败"));
    },
  });

  const unbindMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (provider: OAuthProvider) => webUserApi.unbindOAuth(provider),
    onSuccess(_, provider) {
      setPendingUnbind(null);
      void webQueryClient.invalidateQueries({
        queryKey: ["web", "user", "oauth"],
      });
      toast.success(`已解除 ${OAUTH_PROVIDER_LABELS[provider]} 绑定`);
    },
    onError(error) {
      setPendingUnbind(null);
      toast.error(getErrorMessage(error, "解绑失败"));
    },
  });

  const enabledSet = new Set(providersQuery.data ?? []);
  const identities = identitiesQuery.data ?? [];
  const identityMap = new Map(
    identities.map((item) => [item.provider, item] as const),
  );
  const canUnbindLast =
    identities.length > 1 ||
    Boolean(account?.hasPassword) ||
    Boolean(account?.email);

  return (
    <section className="yozora-surface space-y-5 rounded-2xl p-6 sm:p-7">
      <div className="flex items-start gap-3.5">
        <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/12 text-primary">
          <Link2 className="size-5" />
        </div>
        <div className="space-y-1">
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="font-display text-lg font-semibold tracking-tight">
              第三方账号
            </h2>
            {identities.length > 0 && (
              <Badge variant="secondary" className="font-mono text-[11px]">
                已绑 {identities.length} 项
              </Badge>
            )}
          </div>
          <p className="text-sm text-muted-foreground">
            绑定 GitHub 或 Google 后可使用第三方账号一键登录
          </p>
        </div>
      </div>

      {identitiesQuery.isLoading ? (
        <div className="space-y-3">
          <Skeleton className="h-16 w-full rounded-xl" />
          <Skeleton className="h-16 w-full rounded-xl" />
        </div>
      ) : (
        <div className="divide-y divide-border/60 rounded-xl border border-border/70 bg-muted/20">
          {OAUTH_PROVIDERS.map((provider) => {
            const identity = identityMap.get(provider);
            const enabled = enabledSet.has(provider);
            const isBinding =
              bindMutation.isPending && bindingProvider === provider;

            return (
              <div
                key={provider}
                className="flex flex-wrap items-center justify-between gap-3 px-4 py-3.5"
              >
                <div className="flex min-w-0 items-center gap-3">
                  <div className="flex size-9 shrink-0 items-center justify-center rounded-lg border border-border/70 bg-background/80">
                    <OAuthProviderIcon provider={provider} className="size-4" />
                  </div>
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="text-sm font-medium text-foreground">
                        {OAUTH_PROVIDER_LABELS[provider]}
                      </span>
                      {identity ? (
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
                    <p className="mt-0.5 truncate text-xs text-muted-foreground">
                      {identity
                        ? `${identity.providerUsername || identity.providerEmail || "已授权"} · 绑定于 ${formatDateTime(identity.boundAt)}`
                        : enabled
                          ? `使用 ${OAUTH_PROVIDER_LABELS[provider]} 快捷登录`
                          : "当前环境暂未启用该平台"}
                    </p>
                  </div>
                </div>

                {identity ? (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    disabled={unbindMutation.isPending || !canUnbindLast}
                    title={
                      canUnbindLast
                        ? undefined
                        : "请先绑定邮箱或设置密码后再解绑最后一种登录方式"
                    }
                    onClick={() => setPendingUnbind(provider)}
                    className="text-muted-foreground hover:text-destructive"
                  >
                    <Unlink className="mr-1.5 size-3.5" />
                    解除绑定
                  </Button>
                ) : (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={!enabled || bindMutation.isPending}
                    onClick={() => {
                      setBindingProvider(provider);
                      bindMutation.mutate(provider);
                    }}
                  >
                    {isBinding && (
                      <Loader2 className="mr-1.5 size-3.5 animate-spin" />
                    )}
                    去绑定
                  </Button>
                )}
              </div>
            );
          })}
        </div>
      )}

      <AlertDialog
        open={Boolean(pendingUnbind)}
        onOpenChange={(open) => {
          if (!open) setPendingUnbind(null);
        }}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>
              解除 {pendingUnbind ? OAUTH_PROVIDER_LABELS[pendingUnbind] : ""}{" "}
              绑定？
            </AlertDialogTitle>
            <AlertDialogDescription>
              解绑后将无法再通过该平台直接登录当前账号，后续可随时重新绑定。
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel disabled={unbindMutation.isPending}>
              取消
            </AlertDialogCancel>
            <AlertDialogAction
              disabled={unbindMutation.isPending || !pendingUnbind}
              onClick={() => {
                if (pendingUnbind) {
                  unbindMutation.mutate(pendingUnbind);
                }
              }}
            >
              {unbindMutation.isPending && (
                <Loader2 className="mr-2 size-4 animate-spin" />
              )}
              确认解绑
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </section>
  );
}
