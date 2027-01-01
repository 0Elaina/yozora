import { Button } from "@yozora/ui/components/button";
import { StateView } from "@yozora/ui/components/state-view";
import { Compass, SearchX } from "lucide-react";
import { Link } from "react-router";

export interface WebModulePlaceholderProps {
  title: string;
}

export function WebModulePlaceholder({ title }: WebModulePlaceholderProps) {
  return (
    <StateView
      icon={<Compass className="size-5" />}
      title={title}
      description="内容建设中"
      action={
        <Button variant="outline" asChild className="rounded-full">
          <Link to="/">返回首页</Link>
        </Button>
      }
    />
  );
}

export function WebNotFoundPage() {
  return (
    <StateView
      icon={<SearchX className="size-5" />}
      title="页面不存在"
      action={
        <Button asChild className="rounded-full">
          <Link to="/">返回首页</Link>
        </Button>
      }
    />
  );
}
