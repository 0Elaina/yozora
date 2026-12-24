import { sanitizeRedirectPath } from "@yozora/shared";
import { Link, useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import { RegisterForm } from "./RegisterForm";

export function RegisterPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectParam = searchParams.get("redirect");
  const redirectTarget = sanitizeRedirectPath(redirectParam, "/");
  const loginLink = redirectParam
    ? `/login?redirect=${encodeURIComponent(redirectTarget)}`
    : "/login";

  return (
    <AuthLayout
      title="创建夜空账号"
      subtitle="注册后立即同步追番收藏、观看进度与弹幕互动"
    >
      <RegisterForm
        onSuccess={(payload) => {
          toast.success(`注册成功，欢迎你 ${payload.account.nickname}`);
          navigate(redirectTarget, { replace: true });
        }}
        footer={
          <p className="pt-2 text-center text-sm text-muted-foreground">
            已有账号？{" "}
            <Link
              to={loginLink}
              className="font-medium text-primary underline-offset-4 hover:underline"
            >
              返回登录
            </Link>
          </p>
        }
      />
    </AuthLayout>
  );
}
