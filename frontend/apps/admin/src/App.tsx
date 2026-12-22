import { API_BASE_PATH } from "@yozora/shared";
import { cn } from "@yozora/ui/lib/utils";
import { ShieldCheck } from "lucide-react";

export function App() {
  return (
    <main className="flex min-h-screen items-center justify-center bg-background p-6 text-foreground">
      <section
        className={cn(
          "w-full max-w-md rounded-xl border border-border bg-card p-8 text-center shadow-sm",
        )}
      >
        <div className="mx-auto mb-4 flex size-12 items-center justify-center rounded-full bg-primary/10 text-primary">
          <ShieldCheck className="size-6" />
        </div>
        <h1 className="text-2xl font-semibold tracking-tight">Yozora Admin</h1>
        <p className="mt-2 text-sm text-muted-foreground">
          管理端工程骨架已就绪（API 代理前缀：{API_BASE_PATH}）
        </p>
      </section>
    </main>
  );
}
