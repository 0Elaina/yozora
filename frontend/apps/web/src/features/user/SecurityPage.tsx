import { ActiveSessionsCard } from "./components/ActiveSessionsCard";
import { ChangePasswordCard } from "./components/ChangePasswordCard";
import { EmailBindingCard } from "./components/EmailBindingCard";
import { OAuthConnectionsCard } from "./components/OAuthConnectionsCard";

export function SecurityPage() {
  return (
    <div className="space-y-5">
      <div className="px-1">
        <h1 className="font-display text-xl font-semibold tracking-tight">
          账号安全
        </h1>
        <p className="mt-1 text-sm text-muted-foreground">
          管理登录邮箱、第三方账号、密码与当前活跃设备
        </p>
      </div>
      <EmailBindingCard />
      <OAuthConnectionsCard />
      <ChangePasswordCard />
      <ActiveSessionsCard />
    </div>
  );
}
