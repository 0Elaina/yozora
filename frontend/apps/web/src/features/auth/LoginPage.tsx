import { sanitizeRedirectPath } from "@yozora/shared";
import { Link, useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import { LoginForm } from "./components/LoginForm";
import { OAuthButtons } from "./components/OAuthButtons";

export function LoginPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectParam = searchParams.get("redirect");
  const redirectTarget = sanitizeRedirectPath(redirectParam, "/");
  const registerLink = redirectParam
    ? `/register?redirect=${encodeURIComponent(redirectTarget)}`
    : "/register";

  return (
    <AuthLayout title="欢迎回来" description="使用邮箱或用户名继续追番">
      <LoginForm
        onSuccess={() => {
          toast.success("登录成功");
          navigate(redirectTarget, { replace: true });
        }}
        footer={
          <div className="space-y-4">
            <OAuthButtons redirectPath={redirectTarget} />
            <p className="pt-1 text-center text-sm text-muted-foreground">
              没有账号？{" "}
              <Link
                to={registerLink}
                className="font-medium text-primary underline-offset-4 hover:underline"
              >
                注册
              </Link>
            </p>
          </div>
        }
      />
    </AuthLayout>
  );
}
