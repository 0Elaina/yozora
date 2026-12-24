import { cn } from "@yozora/ui/lib/utils";
import { useId } from "react";

/** Yozora 极简几何 Y 字标（无外框，居中对称双折臂与平行光学切缝） */
export function BrandMark({ className }: { className?: string }) {
  const gradId = useId();

  return (
    <svg
      viewBox="0 0 32 32"
      fill="none"
      aria-hidden="true"
      className={cn("size-7 shrink-0", className)}
    >
      <defs>
        <linearGradient
          id={gradId}
          x1="5"
          y1="5"
          x2="27"
          y2="27"
          gradientUnits="userSpaceOnUse"
        >
          <stop offset="0%" stopColor="var(--primary)" />
          <stop offset="100%" stopColor="var(--starlight)" />
        </linearGradient>
      </defs>
      <path
        d="M5 5H10.6L18.5 16.5V27H13.5V16.5L5 5Z"
        fill={`url(#${gradId})`}
      />
      <path
        d="M21.4 5H27L20.2 15.2L17.3 11.1L21.4 5Z"
        fill="var(--primary)"
        fillOpacity="0.82"
      />
    </svg>
  );
}

export interface BrandLogoProps {
  badge?: string;
  compact?: boolean;
  className?: string;
}

export function BrandLogo({
  badge,
  compact = false,
  className,
}: BrandLogoProps) {
  return (
    <div className={cn("flex items-center gap-2 select-none", className)}>
      <BrandMark />
      {!compact && (
        <div className="flex items-baseline gap-1.5 leading-none">
          <span className="font-display text-[17px] font-semibold tracking-[-0.02em] text-foreground">
            Yozora
          </span>
          {badge && (
            <span className="text-xs font-medium text-muted-foreground">
              {badge}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
