import { cn } from "@yozora/ui/lib/utils";
import { useId } from "react";
import { Badge } from "./badge";

export function BrandMark({ className }: { className?: string }) {
  const gradientId = useId();

  return (
    <svg
      viewBox="0 0 36 36"
      fill="none"
      aria-hidden="true"
      className={cn("size-8 shrink-0", className)}
    >
      <defs>
        <linearGradient
          id={gradientId}
          x1="4"
          y1="4"
          x2="32"
          y2="32"
          gradientUnits="userSpaceOnUse"
        >
          <stop offset="0%" stopColor="var(--primary)" />
          <stop offset="100%" stopColor="var(--starlight)" />
        </linearGradient>
      </defs>
      <rect
        x="2"
        y="2"
        width="32"
        height="32"
        rx="10"
        fill={`url(#${gradientId})`}
        fillOpacity="0.16"
        stroke={`url(#${gradientId})`}
        strokeWidth="1.5"
      />
      {/* 新月弧线 */}
      <path
        d="M22.5 24.5C16.8 25.4 11.5 21.3 10.8 15.6C10.3 11.8 12.1 8.2 15.2 6.5C11.1 7.2 8 10.8 8 15.2C8 20.4 12.2 24.6 17.4 24.6C19.3 24.6 21 24 22.5 24.5Z"
        fill={`url(#${gradientId})`}
      />
      {/* 主星芒 */}
      <path
        d="M23.5 9L24.8 12.7L28.5 14L24.8 15.3L23.5 19L22.2 15.3L18.5 14L22.2 12.7L23.5 9Z"
        fill={`url(#${gradientId})`}
      />
      {/* 伴星点 */}
      <circle cx="26.5" cy="21.5" r="1.5" fill="var(--aurora)" />
    </svg>
  );
}

export interface BrandLogoProps {
  badge?: string;
  subtitle?: string;
  compact?: boolean;
  className?: string;
}

export function BrandLogo({
  badge,
  subtitle,
  compact = false,
  className,
}: BrandLogoProps) {
  return (
    <div className={cn("flex items-center gap-2.5 select-none", className)}>
      <BrandMark className={compact ? "size-8" : "size-9"} />
      {!compact && (
        <div className="flex flex-col leading-none">
          <div className="flex items-center gap-1.5">
            <span className="font-display text-base font-bold tracking-[0.06em] text-foreground">
              YOZORA
            </span>
            {badge && (
              <Badge
                variant="secondary"
                className="h-4.5 px-1.5 font-mono text-[10px] font-semibold tracking-wider uppercase"
              >
                {badge}
              </Badge>
            )}
          </div>
          {subtitle && (
            <span className="mt-0.5 text-[11px] tracking-wide text-muted-foreground">
              {subtitle}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
