import { useMutation, useQuery } from "@tanstack/react-query";
import {
  getErrorMessage,
  OAUTH_PROVIDER_LABELS,
  type OAuthProvider,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { cn } from "@yozora/ui/lib/utils";
import { Loader2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { webAuthApi } from "@/lib/client";
import { OAuthProviderIcon } from "./OAuthProviderIcon";

export interface OAuthButtonsProps {
  redirectPath?: string;
  disabled?: boolean;
}

/** 第三方 OAuth 登录入口按钮组（自动按后端启用列表渲染） */
export function OAuthButtons({
  redirectPath,
  disabled = false,
}: OAuthButtonsProps) {
  const [activeProvider, setActiveProvider] = useState<OAuthProvider | null>(
    null,
  );

  const providersQuery = useQuery({
    queryKey: ["web", "auth", "oauth", "providers"],
    queryFn: () => webAuthApi.listOAuthProviders(),
    staleTime: 5 * 60 * 1000,
    retry: false,
  });

  const authorizeMutation = useMutation({
    meta: { silentError: true },
    mutationFn: (provider: OAuthProvider) =>
      webAuthApi.authorizeOAuth(provider, redirectPath),
    onSuccess(data) {
      window.location.assign(data.authorizeUrl);
    },
    onError(error) {
      setActiveProvider(null);
      toast.error(getErrorMessage(error, "发起第三方授权失败"));
    },
  });

  const providers = providersQuery.data ?? [];
  if (providers.length === 0) {
    return null;
  }

  const busy = disabled || authorizeMutation.isPending;

  return (
    <div className="space-y-3 pt-2">
      <div className="relative flex items-center justify-center">
        <span
          aria-hidden="true"
          className="absolute inset-x-0 top-1/2 h-px bg-border/70"
        />
        <span className="relative bg-card/80 px-3 text-xs text-muted-foreground backdrop-blur-sm">
          或使用第三方账号
        </span>
      </div>

      <div
        className={cn(
          "grid gap-2.5",
          providers.length > 1 ? "grid-cols-2" : "grid-cols-1",
        )}
      >
        {providers.map((provider) => {
          const isLoading =
            authorizeMutation.isPending && activeProvider === provider;
          return (
            <Button
              key={provider}
              type="button"
              variant="outline"
              disabled={busy}
              onClick={() => {
                setActiveProvider(provider);
                authorizeMutation.mutate(provider);
              }}
              className="h-10 gap-2 rounded-xl border-border/80 bg-background/45 hover:bg-background/80"
            >
              {isLoading ? (
                <Loader2 className="size-4 animate-spin" />
              ) : (
                <OAuthProviderIcon provider={provider} />
              )}
              <span>{OAUTH_PROVIDER_LABELS[provider]}</span>
            </Button>
          );
        })}
      </div>
    </div>
  );
}
