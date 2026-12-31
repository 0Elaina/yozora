import { useMutation, useQuery } from "@tanstack/react-query";
import {
  formatDateTime,
  getErrorMessage,
  OAUTH_PROVIDER_LABELS,
  OAUTH_PROVIDERS,
  type OAuthProvider,
  type SecurityReauthParams,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { AlertCircle, Link2, RefreshCw, Unlink } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { OAuthProviderIcon } from "@/features/auth/components/OAuthProviderIcon";
import { SecurityReauthDialog } from "@/features/user/components/SecurityReauthDialog";
import {
  useWebAuth,
  webAuthApi,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

type PendingAction =
  | { type: "bind"; provider: OAuthProvider }
  | { type: "unbind"; provider: OAuthProvider };

export function OAuthConnectionsCard() {
  const account = useWebAuth((state) => state.account);
  const [pendingAction, setPendingAction] = useState<PendingAction | null>(
    null,
  );
  const [dialogError, setDialogError] = useState<string | null>(null);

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
    mutationFn: (params: {
      provider: OAuthProvider;
      reauth: SecurityReauthParams;
    }) => webUserApi.authorizeBindOAuth(params.provider, params.reauth),
    onSuccess(data) {
      setPendingAction(null);
      setDialogError(null);
      window.location.assign(data.authorizeUrl);
    },
    onError(error) {
      setDialogError(getErrorMessage(error, "发起第三方绑定失败"));
    },
  });

  const unbindMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (params: {
      provider: OAuthProvider;
      reauth: SecurityReauthParams;
    }) => webUserApi.unbindOAuth(params.provider, params.reauth),
    onSuccess(_, variables) {
      setPendingAction(null);
      setDialogError(null);
      void webQueryClient.invalidateQueries({
        queryKey: ["web", "user", "oauth"],
      });
      toast.success(`已解除 ${OAUTH_PROVIDER_LABELS[variables.provider]} 绑定`);
    },
    onError(error) {
      setDialogError(getErrorMessage(error, "解绑失败"));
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

  const dialogPending = bindMutation.isPending || unbindMutation.isPending;
  const providerLabel = pendingAction
    ? OAUTH_PROVIDER_LABELS[pendingAction.provider]
    : "";

  const handleConfirmReauth = (reauth: SecurityReauthParams) => {
    if (!pendingAction) return;
    setDialogError(null);
    if (pendingAction.type === "bind") {
      bindMutation.mutate({ provider: pendingAction.provider, reauth });
      return;
    }
    unbindMutation.mutate({ provider: pendingAction.provider, reauth });
  };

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
            {identitiesQuery.isSuccess && identities.length > 0 && (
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
      ) : identitiesQuery.isError && !identitiesQuery.data ? (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-destructive/30 bg-destructive/5 px-4 py-3.5 text-sm">
          <div className="flex items-center gap-2.5 text-destructive">
            <AlertCircle className="size-4 shrink-0" />
            <span>
              {getErrorMessage(
                identitiesQuery.error,
                "加载第三方账号绑定状态失败",
              )}
            </span>
          </div>
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={identitiesQuery.isFetching}
            onClick={() => void identitiesQuery.refetch()}
          >
            <RefreshCw
              className={`mr-1.5 size-3.5 ${identitiesQuery.isFetching ? "animate-spin" : ""}`}
            />
            重试
          </Button>
        </div>
      ) : (
        <div className="divide-y divide-border/60 rounded-xl border border-border/70 bg-muted/20">
          {OAUTH_PROVIDERS.map((provider) => {
            const identity = identityMap.get(provider);
            const enabled = enabledSet.has(provider);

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
                    disabled={dialogPending || !canUnbindLast}
                    title={
                      canUnbindLast
                        ? undefined
                        : "请先绑定邮箱或设置密码后再解绑最后一种登录方式"
                    }
                    onClick={() => {
                      setDialogError(null);
                      setPendingAction({ type: "unbind", provider });
                    }}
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
                    disabled={!enabled || dialogPending}
                    onClick={() => {
                      setDialogError(null);
                      setPendingAction({ type: "bind", provider });
                    }}
                  >
                    去绑定
                  </Button>
                )}
              </div>
            );
          })}
        </div>
      )}

      <SecurityReauthDialog
        open={Boolean(pendingAction)}
        onOpenChange={(open) => {
          if (!open) {
            setPendingAction(null);
            setDialogError(null);
          }
        }}
        title={
          pendingAction?.type === "unbind"
            ? `验证身份以解除 ${providerLabel} 绑定`
            : `验证身份以绑定 ${providerLabel}`
        }
        description={
          pendingAction?.type === "unbind"
            ? "解绑后将无法再通过该平台直接登录当前账号，后续可随时重新绑定。"
            : "为保护账号安全，请先验证当前账号身份后再前往第三方平台完成授权。"
        }
        confirmLabel={
          pendingAction?.type === "unbind" ? "确认解绑" : "继续授权"
        }
        confirmVariant={
          pendingAction?.type === "unbind" ? "destructive" : "default"
        }
        hasPassword={Boolean(account?.hasPassword)}
        currentEmail={account?.email ?? null}
        pending={dialogPending}
        errorMessage={dialogError}
        onClearError={() => setDialogError(null)}
        onConfirm={handleConfirmReauth}
      />
    </section>
  );
}
