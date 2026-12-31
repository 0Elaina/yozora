import { sanitizeRedirectPath } from "@yozora/shared";
import { Link, useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import { OAuthButtons } from "./components/OAuthButtons";
import { RegisterForm } from "./components/RegisterForm";

export function RegisterPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectParam = searchParams.get("redirect");
  const redirectTarget = sanitizeRedirectPath(redirectParam, "/");
  const loginLink = redirectParam
    ? `/login?redirect=${encodeURIComponent(redirectTarget)}`
    : "/login";

  return (
    <AuthLayout title="创建账号" description="验证邮箱后即可开启你的追番记录">
      <RegisterForm
        onSuccess={() => {
          toast.success("注册成功");
          navigate(redirectTarget, { replace: true });
        }}
        footer={
          <div className="space-y-4">
            <OAuthButtons redirectPath={redirectTarget} />
            <p className="pt-1 text-center text-sm text-muted-foreground">
              已有账号？{" "}
              <Link
                to={loginLink}
                className="font-medium text-primary underline-offset-4 hover:underline"
              >
                登录
              </Link>
            </p>
          </div>
        }
      />
    </AuthLayout>
  );
}
