import {
  getErrorMessage,
  OAUTH_CALLBACK_ERROR_MESSAGES,
  OAUTH_PROVIDER_LABELS,
  sanitizeRedirectPath,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { AlertCircle, Loader2 } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import {
  useWebAuth,
  webAuthApi,
  webAuthStore,
  webQueryClient,
  webUserApi,
} from "@/lib/client";

/** 第三方 OAuth 回调中转页（同时处理游客登录换票与已登录用户绑定完结） */
export function OAuthCallbackPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const authStatus = useWebAuth((state) => state.status);

  const ticket = searchParams.get("ticket");
  const action = searchParams.get("action") === "BIND" ? "BIND" : "LOGIN";
  const callbackError = searchParams.get("error");

  const [errorMessage, setErrorMessage] = useState<string | null>(() => {
    if (callbackError) {
      return (
        OAUTH_CALLBACK_ERROR_MESSAGES[callbackError] ??
        "第三方授权未完成，请重试"
      );
    }
    if (!ticket) {
      return "缺少授权凭证参数，请重新发起授权";
    }
    return null;
  });

  // 防止 React StrictMode 开发态双触发重复核销一次性票据
  const handledKeyRef = useRef<string | null>(null);

  useEffect(() => {
    if (callbackError || !ticket) return;
    // 等待冷启动 bootstrapWebAuth() 完成再消费票据，防止迟到的 /refresh 响应覆盖或清除刚写入的刷新令牌 Cookie
    if (authStatus === "hydrating") return;

    const requestKey = `${action}:${ticket}`;
    if (handledKeyRef.current === requestKey) return;
    handledKeyRef.current = requestKey;

    if (action === "BIND") {
      if (authStatus !== "authenticated") {
        setErrorMessage("当前登录状态已失效，请重新登录后再绑定第三方账号");
        return;
      }
      void webUserApi
        .completeBindOAuth(ticket)
        .then((identity) => {
          void webQueryClient.invalidateQueries({
            queryKey: ["web", "user", "oauth"],
          });
          toast.success(
            `已绑定 ${OAUTH_PROVIDER_LABELS[identity.provider]} 账号`,
          );
          navigate("/me/security", { replace: true });
        })
        .catch((error) => {
          setErrorMessage(getErrorMessage(error, "绑定第三方账号失败"));
        });
      return;
    }

    void webAuthApi
      .exchangeOAuthTicket(ticket)
      .then((payload) => {
        webAuthStore.getState().setSession(payload);
        void webQueryClient.invalidateQueries();
        toast.success("登录成功");
        navigate(sanitizeRedirectPath(payload.redirectPath, "/"), {
          replace: true,
        });
      })
      .catch((error) => {
        setErrorMessage(getErrorMessage(error, "第三方登录失败"));
      });
  }, [action, authStatus, callbackError, navigate, ticket]);

  const fallbackPath = action === "BIND" ? "/me/security" : "/login";
  const fallbackLabel = action === "BIND" ? "返回账号安全" : "返回登录页";

  return (
    <AuthLayout
      title={action === "BIND" ? "绑定第三方账号" : "第三方登录"}
      description={
        errorMessage ? "未能完成本次授权流程" : "正在验证第三方授权凭证..."
      }
    >
      {errorMessage ? (
        <div className="space-y-5">
          <Alert variant="destructive">
            <AlertCircle className="size-4" />
            <AlertDescription>{errorMessage}</AlertDescription>
          </Alert>
          <Button asChild className="h-10 w-full">
            <Link to={fallbackPath}>{fallbackLabel}</Link>
          </Button>
        </div>
      ) : (
        <div className="flex flex-col items-center justify-center gap-3 py-8 text-sm text-muted-foreground">
          <Loader2 className="size-7 animate-spin text-primary" />
          <p>请稍候，正在同步账号状态...</p>
        </div>
      )}
    </AuthLayout>
  );
}
