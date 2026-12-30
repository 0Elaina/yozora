import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { cn } from "@yozora/ui/lib/utils";
import { KeyRound, Loader2 } from "lucide-react";
import { type ComponentProps, useEffect, useState } from "react";

const DEFAULT_COOLDOWN_SECONDS = 60;

export interface EmailCodeFieldProps {
  id: string;
  label?: string;
  error?: string;
  inputProps: ComponentProps<typeof Input>;
  sending: boolean;
  disabled?: boolean;
  onSendCode: () => Promise<boolean>;
}

/** 复用型邮箱验证码输入与内嵌 60 秒发送倒计时控件 */
export function EmailCodeField({
  id,
  label = "邮箱验证码",
  error,
  inputProps,
  sending,
  disabled = false,
  onSendCode,
}: EmailCodeFieldProps) {
  const [countdown, setCountdown] = useState(0);

  useEffect(() => {
    if (countdown <= 0) return;
    const timer = window.setInterval(() => {
      setCountdown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [countdown]);

  const handleSend = async () => {
    if (sending || countdown > 0 || disabled) return;
    const ok = await onSendCode();
    if (ok) {
      setCountdown(DEFAULT_COOLDOWN_SECONDS);
    }
  };

  return (
    <div className="space-y-1.5">
      <Label htmlFor={id}>{label}</Label>
      <div className="relative flex items-center">
        <KeyRound className="pointer-events-none absolute left-3 size-4 text-muted-foreground/80" />
        <Input
          id={id}
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          placeholder="6 位数字验证码"
          aria-invalid={Boolean(error)}
          {...inputProps}
          className={cn(
            "h-10 pr-28 pl-9 font-mono tracking-[0.22em]",
            inputProps.className,
          )}
        />
        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={disabled || sending || countdown > 0}
          onClick={() => void handleSend()}
          className="absolute right-1.5 h-7 rounded-md px-2.5 text-xs font-medium text-primary hover:bg-primary/10 hover:text-primary"
        >
          {sending ? (
            <Loader2 className="size-3.5 animate-spin" />
          ) : countdown > 0 ? (
            <span className="font-mono tabular-nums text-muted-foreground">
              {countdown}s 后重发
            </span>
          ) : (
            "获取验证码"
          )}
        </Button>
      </div>
      {error && <p className="text-xs text-destructive">{error}</p>}
    </div>
  );
}
