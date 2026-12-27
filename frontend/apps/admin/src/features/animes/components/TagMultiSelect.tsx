import { ANIME_TAGS_MAX } from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Command,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from "@yozora/ui/components/command";
import {
  Popover,
  PopoverContent,
  PopoverTrigger,
} from "@yozora/ui/components/popover";
import { cn } from "@yozora/ui/lib/utils";
import { Check, ChevronsUpDown, X } from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";

export interface TagSelectOption {
  id: string;
  name: string;
  featured?: boolean;
  disabled?: boolean;
}

export interface TagMultiSelectProps {
  options: TagSelectOption[];
  value: string[];
  onChange: (nextIds: string[]) => void;
  disabled?: boolean;
}

export function TagMultiSelect({
  options,
  value,
  onChange,
  disabled = false,
}: TagMultiSelectProps) {
  const [open, setOpen] = useState(false);

  const selectedSet = useMemo(() => new Set(value), [value]);
  const optionMap = useMemo(
    () => new Map(options.map((item) => [item.id, item])),
    [options],
  );

  const toggleTag = (tagId: string) => {
    if (selectedSet.has(tagId)) {
      onChange(value.filter((id) => id !== tagId));
      return;
    }
    if (value.length >= ANIME_TAGS_MAX) {
      toast.error(`最多关联 ${ANIME_TAGS_MAX} 个标签`);
      return;
    }
    onChange([...value, tagId]);
  };

  return (
    <div className="space-y-2.5">
      <Popover open={open} onOpenChange={setOpen}>
        <PopoverTrigger asChild>
          <Button
            type="button"
            variant="outline"
            role="combobox"
            aria-expanded={open}
            disabled={disabled}
            className="w-full justify-between font-normal"
          >
            <span
              className={cn(
                "truncate",
                value.length === 0 && "text-muted-foreground",
              )}
            >
              {value.length > 0
                ? `已选择 ${value.length} / ${ANIME_TAGS_MAX} 个标签`
                : "搜索并选择关联标签"}
            </span>
            <ChevronsUpDown className="ml-2 size-4 shrink-0 opacity-50" />
          </Button>
        </PopoverTrigger>
        <PopoverContent align="start" className="w-80 p-0">
          <Command>
            <CommandInput placeholder="搜索标签名称..." />
            <CommandList className="max-h-64">
              <CommandEmpty>未找到匹配的标签</CommandEmpty>
              <CommandGroup>
                {options.map((option) => {
                  const selected = selectedSet.has(option.id);
                  return (
                    <CommandItem
                      key={option.id}
                      value={`${option.name} ${option.id}`}
                      onSelect={() => toggleTag(option.id)}
                    >
                      <Check
                        className={cn(
                          "size-4 shrink-0",
                          selected ? "opacity-100" : "opacity-0",
                        )}
                      />
                      <span className="truncate">{option.name}</span>
                      {option.featured && (
                        <Badge
                          variant="secondary"
                          className="ml-auto px-1.5 py-0 text-[10px]"
                        >
                          推荐
                        </Badge>
                      )}
                      {option.disabled && (
                        <span className="ml-auto text-xs text-muted-foreground">
                          已停用
                        </span>
                      )}
                    </CommandItem>
                  );
                })}
              </CommandGroup>
            </CommandList>
          </Command>
        </PopoverContent>
      </Popover>

      {value.length > 0 && (
        <div className="flex flex-wrap gap-1.5">
          {value.map((tagId) => {
            const option = optionMap.get(tagId);
            return (
              <Badge
                key={tagId}
                variant={option?.disabled ? "outline" : "secondary"}
                className="gap-1 pr-1.5 font-normal"
              >
                <span>
                  {option?.name ?? tagId}
                  {option?.disabled ? "（已停用）" : ""}
                </span>
                <button
                  type="button"
                  disabled={disabled}
                  aria-label={`移除标签 ${option?.name ?? tagId}`}
                  onClick={() => onChange(value.filter((id) => id !== tagId))}
                  className="rounded-full p-0.5 text-muted-foreground transition-colors hover:bg-foreground/10 hover:text-foreground disabled:pointer-events-none"
                >
                  <X className="size-3" />
                </button>
              </Badge>
            );
          })}
        </div>
      )}
    </div>
  );
}
