import { sanitizeRedirectPath } from "@yozora/shared";
import { Link, useNavigate, useSearchParams } from "react-router";
import { toast } from "sonner";
import { AuthLayout } from "@/layouts/AuthLayout";
import { LoginForm } from "./LoginForm";

export function LoginPage() {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectParam = searchParams.get("redirect");
  const redirectTarget = sanitizeRedirectPath(redirectParam, "/");
  const registerLink = redirectParam
    ? `/register?redirect=${encodeURIComponent(redirectTarget)}`
    : "/register";

  return (
    <AuthLayout title="欢迎回到夜空" subtitle="使用你的 Yozora 账号继续追番">
      <LoginForm
        onSuccess={(payload) => {
          toast.success(`欢迎回来，${payload.account.nickname}`);
          navigate(redirectTarget, { replace: true });
        }}
        footer={
          <p className="pt-2 text-center text-sm text-muted-foreground">
            还没有账号？{" "}
            <Link
              to={registerLink}
              className="font-medium text-primary underline-offset-4 hover:underline"
            >
              立即注册
            </Link>
          </p>
        }
      />
    </AuthLayout>
  );
}
