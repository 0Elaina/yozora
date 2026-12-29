import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { ArrowLeft } from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { Link } from "react-router";

export interface AuthLayoutProps {
  title: string;
  description?: string;
  children: ReactNode;
}

/** 居中液态玻璃单卡认证布局 */
export function AuthLayout({ title, description, children }: AuthLayoutProps) {
  return (
    <div className="yozora-canvas flex min-h-screen flex-col justify-between p-6 text-foreground">
      <div className="mx-auto flex w-full max-w-5xl items-center justify-between">
        <Button
          variant="ghost"
          size="sm"
          asChild
          className="gap-1.5 rounded-full text-muted-foreground hover:text-foreground"
        >
          <Link to="/">
            <ArrowLeft className="size-4" />
            返回首页
          </Link>
        </Button>
        <ThemeToggle className="rounded-full" />
      </div>

      <motion.div
        initial={{ opacity: 0, y: 12, scale: 0.99 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ duration: 0.28, ease: [0.22, 1, 0.36, 1] }}
        className="mx-auto my-auto flex w-full max-w-[396px] flex-col items-center py-10"
      >
        <Link
          to="/"
          className="mb-7 transition-opacity duration-200 hover:opacity-80"
        >
          <BrandLogo />
        </Link>

        <div className="yozora-liquid-glass w-full rounded-3xl p-7 sm:p-8">
          <div className="mb-6">
            <h1 className="font-display text-xl font-semibold tracking-tight text-foreground">
              {title}
            </h1>
            {description && (
              <p className="mt-1 text-sm text-muted-foreground">
                {description}
              </p>
            )}
          </div>
          {children}
        </div>
      </motion.div>

      <div className="h-6" />
    </div>
  );
}
