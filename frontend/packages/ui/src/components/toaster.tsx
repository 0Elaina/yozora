import {
  AlertCircle,
  AlertTriangle,
  Check,
  Info,
  Loader2,
  X,
} from "lucide-react";
import type { ReactNode } from "react";
import { Toaster, type ToasterProps } from "sonner";
import { useTheme } from "./theme-provider";

function ToastIconBadge({
  className,
  children,
}: {
  className: string;
  children: ReactNode;
}) {
  return (
    <span
      className={`flex size-7 shrink-0 items-center justify-center rounded-full ring-1 ${className}`}
    >
      {children}
    </span>
  );
}

/** 跟随当前主题的液态玻璃通知容器（双端默认右下角叠层弹出） */
export function AppToaster({
  position = "bottom-right",
  duration = 3600,
  visibleToasts = 4,
  gap = 10,
  offset = 20,
  closeButton = true,
  icons,
  toastOptions,
  ...props
}: ToasterProps) {
  const { resolvedTheme } = useTheme();

  return (
    <Toaster
      theme={resolvedTheme}
      position={position}
      duration={duration}
      visibleToasts={visibleToasts}
      gap={gap}
      offset={offset}
      closeButton={closeButton}
      icons={{
        success: (
          <ToastIconBadge className="bg-primary/14 text-primary ring-primary/25">
            <Check className="size-3.5 stroke-[2.5]" />
          </ToastIconBadge>
        ),
        error: (
          <ToastIconBadge className="bg-destructive/14 text-destructive ring-destructive/30">
            <AlertCircle className="size-3.5" />
          </ToastIconBadge>
        ),
        warning: (
          <ToastIconBadge className="bg-chart-5/15 text-chart-5 ring-chart-5/30">
            <AlertTriangle className="size-3.5" />
          </ToastIconBadge>
        ),
        info: (
          <ToastIconBadge className="bg-starlight/15 text-starlight ring-starlight/30">
            <Info className="size-3.5" />
          </ToastIconBadge>
        ),
        loading: (
          <ToastIconBadge className="bg-primary/12 text-primary ring-primary/20">
            <Loader2 className="size-3.5 animate-spin" />
          </ToastIconBadge>
        ),
        close: <X className="size-3.5" />,
        ...icons,
      }}
      toastOptions={{
        unstyled: true,
        ...toastOptions,
        classNames: {
          toast:
            "yozora-toast-glass group pointer-events-auto relative flex w-[var(--width)] items-center gap-3 rounded-2xl px-3.5 py-3 pr-9 text-foreground transition-colors",
          success: "!border-primary/35",
          error: "!border-destructive/40",
          warning: "!border-chart-5/40",
          info: "!border-starlight/40",
          icon: "shrink-0 flex items-center justify-center",
          content: "flex min-w-0 flex-1 flex-col",
          title: "text-sm font-medium leading-snug text-foreground",
          description: "mt-0.5 text-xs leading-relaxed text-muted-foreground",
          closeButton:
            "absolute top-1/2 right-2.5 flex size-6 -translate-y-1/2 items-center justify-center rounded-full text-muted-foreground/75 opacity-0 transition-all hover:bg-foreground/10 hover:text-foreground focus-visible:opacity-100 group-hover:opacity-100",
          actionButton:
            "shrink-0 rounded-lg bg-primary px-2.5 py-1 text-xs font-medium text-primary-foreground transition-opacity hover:opacity-90",
          cancelButton:
            "shrink-0 rounded-lg bg-muted px-2.5 py-1 text-xs font-medium text-muted-foreground transition-colors hover:text-foreground",
          ...toastOptions?.classNames,
        },
      }}
      {...props}
    />
  );
}
