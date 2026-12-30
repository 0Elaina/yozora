import { ActiveSessionsCard } from "./components/ActiveSessionsCard";
import { ChangePasswordCard } from "./components/ChangePasswordCard";
import { EmailBindingCard } from "./components/EmailBindingCard";

export function SecurityPage() {
  return (
    <div className="space-y-5">
      <div className="px-1">
        <h1 className="font-display text-xl font-semibold tracking-tight">
          账号安全
        </h1>
        <p className="mt-1 text-sm text-muted-foreground">
          管理登录邮箱、密码与当前活跃设备
        </p>
      </div>
      <EmailBindingCard />
      <ChangePasswordCard />
      <ActiveSessionsCard />
    </div>
  );
}
