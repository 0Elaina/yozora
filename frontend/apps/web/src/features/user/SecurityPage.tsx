import { ActiveSessionsCard } from "./components/ActiveSessionsCard";
import { ChangePasswordCard } from "./components/ChangePasswordCard";

export function SecurityPage() {
  return (
    <div className="space-y-6">
      <ChangePasswordCard />
      <ActiveSessionsCard />
    </div>
  );
}
