import type { PublicCategory } from "@yozora/shared";
import { Label } from "@yozora/ui/components/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Switch } from "@yozora/ui/components/switch";

export interface ImportOptionsValue {
  categoryId: string | null;
  syncEpisodes: boolean;
  autoCreateTags: boolean;
  autoSyncEnabled: boolean;
}

export const DEFAULT_IMPORT_OPTIONS: ImportOptionsValue = {
  categoryId: null,
  syncEpisodes: true,
  autoCreateTags: false,
  autoSyncEnabled: true,
};

const AUTO_CATEGORY_VALUE = "__AUTO__";

export interface ImportOptionsFieldsProps {
  value: ImportOptionsValue;
  onChange: (next: ImportOptionsValue) => void;
  categories: PublicCategory[];
  suggestedCategoryCode?: string | null;
  disabled?: boolean;
  idPrefix: string;
}

/** 单部导入与批量导入共用的导入选项表单片段 */
export function ImportOptionsFields({
  value,
  onChange,
  categories,
  suggestedCategoryCode,
  disabled,
  idPrefix,
}: ImportOptionsFieldsProps) {
  const matchedSuggested = suggestedCategoryCode
    ? categories.find((item) => item.code === suggestedCategoryCode)
    : undefined;
  const autoLabel = matchedSuggested
    ? `自动匹配（${matchedSuggested.name}）`
    : suggestedCategoryCode
      ? `自动匹配（${suggestedCategoryCode}）`
      : "自动匹配";

  return (
    <div className="space-y-3">
      <div className="space-y-1.5">
        <Label htmlFor={`${idPrefix}-category`} className="text-xs">
          番剧分类
        </Label>
        <Select
          value={value.categoryId ?? AUTO_CATEGORY_VALUE}
          disabled={disabled}
          onValueChange={(next) =>
            onChange({
              ...value,
              categoryId: next === AUTO_CATEGORY_VALUE ? null : next,
            })
          }
        >
          <SelectTrigger id={`${idPrefix}-category`} className="h-9">
            <SelectValue placeholder={autoLabel} />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={AUTO_CATEGORY_VALUE}>{autoLabel}</SelectItem>
            {categories.map((category) => (
              <SelectItem key={category.id} value={category.id}>
                {category.name}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>

      <div className="grid gap-2.5 sm:grid-cols-3">
        <div className="flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3 py-2">
          <Label
            htmlFor={`${idPrefix}-episodes`}
            className="cursor-pointer text-xs font-normal"
          >
            同步分集
          </Label>
          <Switch
            id={`${idPrefix}-episodes`}
            checked={value.syncEpisodes}
            disabled={disabled}
            onCheckedChange={(checked) =>
              onChange({ ...value, syncEpisodes: checked })
            }
          />
        </div>

        <div className="flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3 py-2">
          <Label
            htmlFor={`${idPrefix}-tags`}
            className="cursor-pointer text-xs font-normal"
          >
            自动建标签
          </Label>
          <Switch
            id={`${idPrefix}-tags`}
            checked={value.autoCreateTags}
            disabled={disabled}
            onCheckedChange={(checked) =>
              onChange({ ...value, autoCreateTags: checked })
            }
          />
        </div>

        <div className="flex items-center justify-between gap-2 rounded-xl border border-border/70 bg-background/60 px-3 py-2">
          <Label
            htmlFor={`${idPrefix}-autosync`}
            className="cursor-pointer text-xs font-normal"
          >
            开启自动追更
          </Label>
          <Switch
            id={`${idPrefix}-autosync`}
            checked={value.autoSyncEnabled}
            disabled={disabled}
            onCheckedChange={(checked) =>
              onChange({ ...value, autoSyncEnabled: checked })
            }
          />
        </div>
      </div>
    </div>
  );
}
