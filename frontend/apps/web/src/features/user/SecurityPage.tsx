import { ActiveSessionsCard } from "./components/ActiveSessionsCard";
import { ChangePasswordCard } from "./components/ChangePasswordCard";
import { EmailBindingCard } from "./components/EmailBindingCard";

export function SecurityPage() {
  return (
    <div className="space-y-6">
      <EmailBindingCard />
      <ChangePasswordCard />
      <ActiveSessionsCard />
    </div>
  );
}
