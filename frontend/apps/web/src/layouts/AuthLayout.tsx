import { BrandLogo } from "@yozora/ui/components/brand-mark";
import { Button } from "@yozora/ui/components/button";
import { ThemeToggle } from "@yozora/ui/components/theme-provider";
import { ArrowLeft } from "lucide-react";
import { motion } from "motion/react";
import type { ReactNode } from "react";
import { Link } from "react-router";

export interface AuthLayoutProps {
  title: string;
  children: ReactNode;
}

/** 居中极简单卡认证布局 */
export function AuthLayout({ title, children }: AuthLayoutProps) {
  return (
    <div className="yozora-starfield flex min-h-screen flex-col justify-between bg-background p-6 text-foreground">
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
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.24, ease: "easeOut" }}
        className="mx-auto my-auto flex w-full max-w-sm flex-col items-center py-10"
      >
        <Link to="/" className="mb-6 transition-opacity hover:opacity-85">
          <BrandLogo />
        </Link>

        <div className="w-full rounded-2xl border border-border/80 bg-card/90 p-7 shadow-lg shadow-primary/5 backdrop-blur-md">
          <h1 className="mb-6 font-display text-xl font-semibold tracking-tight text-foreground">
            {title}
          </h1>
          {children}
        </div>
      </motion.div>

      <div className="h-6" />
    </div>
  );
}
