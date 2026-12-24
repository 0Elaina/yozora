import { sanitizeRedirectPath } from "@yozora/shared";
import { PageLoading } from "@yozora/ui/components/state-view";
import { Navigate, Outlet, useLocation, useSearchParams } from "react-router";
import { useAdminAuth } from "@/lib/client";

/** 管理端严苛鉴权守卫：阻塞等待静默续期完成，未登录一律回跳 /login */
export function RequireAdminAuth() {
  const status = useAdminAuth((state) => state.status);
  const location = useLocation();

  if (status === "hydrating") {
    return <PageLoading label="正在校验管理员会话..." />;
  }

  if (status !== "authenticated") {
    const target = `${location.pathname}${location.search}`;
    const redirect = encodeURIComponent(sanitizeRedirectPath(target, "/"));
    return <Navigate to={`/login?redirect=${redirect}`} replace />;
  }

  return <Outlet />;
}

/** 管理端登录页守卫：若 Cookie 有效且已恢复会话，直接回跳控制台 */
export function AdminGuestOnlyRoute() {
  const status = useAdminAuth((state) => state.status);
  const [searchParams] = useSearchParams();

  if (status === "hydrating") {
    return <PageLoading label="正在检查登录状态..." />;
  }

  if (status === "authenticated") {
    const target = sanitizeRedirectPath(searchParams.get("redirect"), "/");
    return <Navigate to={target} replace />;
  }

  return <Outlet />;
}
