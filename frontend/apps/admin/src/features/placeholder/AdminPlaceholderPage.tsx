import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { SearchX } from "lucide-react";
import { Link } from "react-router";

export function AdminNotFoundPage() {
  return (
    <StateView
      icon={<SearchX className="size-5" />}
      title="页面不存在"
      action={
        <Button asChild>
          <Link to="/">返回概览</Link>
        </Button>
      }
    />
  );
}
