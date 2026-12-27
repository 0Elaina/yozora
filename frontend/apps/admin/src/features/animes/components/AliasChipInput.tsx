import { ANIME_ALIAS_MAX_LENGTH, ANIME_ALIASES_MAX } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import { Plus, X } from "lucide-react";
import { type KeyboardEvent, useState } from "react";
import { toast } from "sonner";

export interface AliasChipInputProps {
  value: string[];
  onChange: (next: string[]) => void;
  disabled?: boolean;
}

export function AliasChipInput({
  value,
  onChange,
  disabled = false,
}: AliasChipInputProps) {
  const [draft, setDraft] = useState("");

  const addAlias = () => {
    const trimmed = draft.trim();
    if (!trimmed) return;
    if (trimmed.length > ANIME_ALIAS_MAX_LENGTH) {
      toast.error(`单条别名不能超过 ${ANIME_ALIAS_MAX_LENGTH} 个字符`);
      return;
    }
    if (value.includes(trimmed)) {
      setDraft("");
      return;
    }
    if (value.length >= ANIME_ALIASES_MAX) {
      toast.error(`别名最多支持 ${ANIME_ALIASES_MAX} 条`);
      return;
    }
    onChange([...value, trimmed]);
    setDraft("");
  };

  const handleKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.nativeEvent.isComposing || event.keyCode === 229) return;
    if (event.key === "Enter") {
      event.preventDefault();
      addAlias();
    }
  };

  return (
    <div className="space-y-2.5">
      <div className="flex items-center gap-2">
        <Input
          value={draft}
          disabled={disabled || value.length >= ANIME_ALIASES_MAX}
          maxLength={ANIME_ALIAS_MAX_LENGTH}
          placeholder="输入别名后按回车或点击添加"
          onChange={(event) => setDraft(event.target.value)}
          onKeyDown={handleKeyDown}
          onBlur={addAlias}
        />
        <Button
          type="button"
          variant="outline"
          size="sm"
          className="h-9 shrink-0"
          disabled={
            disabled || !draft.trim() || value.length >= ANIME_ALIASES_MAX
          }
          onClick={addAlias}
        >
          <Plus className="mr-1 size-3.5" />
          添加
        </Button>
      </div>

      {value.length > 0 && (
        <div className="flex flex-wrap gap-1.5">
          {value.map((alias) => (
            <Badge
              key={alias}
              variant="secondary"
              className="max-w-full gap-1 pr-1.5 font-normal"
            >
              <span className="truncate">{alias}</span>
              <button
                type="button"
                disabled={disabled}
                aria-label={`移除别名 ${alias}`}
                onClick={() => onChange(value.filter((item) => item !== alias))}
                className="rounded-full p-0.5 text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground disabled:pointer-events-none"
              >
                <X className="size-3" />
              </button>
            </Badge>
          ))}
        </div>
      )}
    </div>
  );
}
