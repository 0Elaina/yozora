import { sanitizeRedirectPath } from "@yozora/shared";
import { PageLoading } from "@yozora/ui/components/state-view";
import { Navigate, Outlet, useLocation, useSearchParams } from "react-router";
import { useWebAuth } from "@/lib/client";

/** C 端受保护路由守卫：等待静默续期完成，未登录则携回跳地址跳转 /login */
export function RequireUserAuth() {
  const status = useWebAuth((state) => state.status);
  const location = useLocation();

  if (status === "hydrating") {
    return <PageLoading fullScreen={false} label="正在校验登录状态..." />;
  }

  if (status !== "authenticated") {
    const target = `${location.pathname}${location.search}`;
    const redirect = encodeURIComponent(sanitizeRedirectPath(target, "/"));
    return <Navigate to={`/login?redirect=${redirect}`} replace />;
  }

  return <Outlet />;
}

/** C 端访客专属路由（登录/注册页）：已登录时自动回跳至目标页 */
export function GuestOnlyRoute() {
  const status = useWebAuth((state) => state.status);
  const [searchParams] = useSearchParams();

  if (status === "authenticated") {
    const target = sanitizeRedirectPath(searchParams.get("redirect"), "/");
    return <Navigate to={target} replace />;
  }

  return <Outlet />;
}
