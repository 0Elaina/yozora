import { cn } from "@yozora/ui/lib/utils";

export interface PasswordStrengthBarProps {
  password: string;
}

function evaluateStrength(password: string): 0 | 1 | 2 | 3 {
  if (!password) return 0;
  let score = 0;
  if (password.length >= 8) score += 1;
  const classes = [
    /[a-z]/.test(password),
    /[A-Z]/.test(password),
    /\d/.test(password),
    /[^A-Za-z0-9]/.test(password),
  ].filter(Boolean).length;
  if (classes >= 2) score += 1;
  if (password.length >= 12 && classes >= 3) score += 1;
  return Math.max(1, Math.min(3, score)) as 1 | 2 | 3;
}

const STRENGTH_META = {
  1: { label: "较弱", color: "bg-destructive", text: "text-destructive" },
  2: { label: "中等", color: "bg-amber-500", text: "text-amber-500" },
  3: { label: "较强", color: "bg-emerald-500", text: "text-emerald-500" },
} as const;

/** 轻量 3 格密码强度指示条 */
export function PasswordStrengthBar({ password }: PasswordStrengthBarProps) {
  const level = evaluateStrength(password);
  if (level === 0) return null;

  const meta = STRENGTH_META[level];
  return (
    <div className="flex items-center gap-2 pt-1">
      <div className="grid flex-1 grid-cols-3 gap-1.5">
        {[1, 2, 3].map((step) => (
          <span
            key={step}
            className={cn(
              "h-1 rounded-full transition-colors duration-200",
              step <= level ? meta.color : "bg-border/70",
            )}
          />
        ))}
      </div>
      <span className={cn("text-[11px] font-medium", meta.text)}>
        强度：{meta.label}
      </span>
    </div>
  );
}
