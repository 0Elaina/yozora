import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { Loader2 } from "lucide-react";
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

/** 复用型邮箱验证码输入与 60 秒发送倒计时控件 */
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
      <div className="flex gap-2">
        <Input
          id={id}
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          placeholder="6 位数字验证码"
          aria-invalid={Boolean(error)}
          className="font-mono tracking-widest"
          {...inputProps}
        />
        <Button
          type="button"
          variant="outline"
          disabled={disabled || sending || countdown > 0}
          onClick={() => void handleSend()}
          className="w-28 shrink-0"
        >
          {sending ? (
            <Loader2 className="size-4 animate-spin" />
          ) : countdown > 0 ? (
            `${countdown}s 后重发`
          ) : (
            "获取验证码"
          )}
        </Button>
      </div>
      {error && <p className="text-xs text-destructive">{error}</p>}
    </div>
  );
}
