import {
  ENABLE_STATUS_LABELS,
  ENABLE_STATUSES,
  type EnableStatus,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { Input } from "@yozora/ui/components/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Search, X } from "lucide-react";
import { AnimatePresence, motion } from "motion/react";
import { type FormEvent, useEffect, useState } from "react";

const ALL_STATUS_VALUE = "ALL";

export interface CategoriesToolbarProps {
  keyword: string;
  status: EnableStatus | undefined;
  selectedCount: number;
  submitting: boolean;
  onSearch: (keyword: string) => void;
  onStatusChange: (status: EnableStatus | null) => void;
  onReset: () => void;
  onBatchStatus: (targetStatus: EnableStatus) => void;
  onBatchDelete: () => void;
  onClearSelection: () => void;
}

export function CategoriesToolbar({
  keyword,
  status,
  selectedCount,
  submitting,
  onSearch,
  onStatusChange,
  onReset,
  onBatchStatus,
  onBatchDelete,
  onClearSelection,
}: CategoriesToolbarProps) {
  const [keywordInput, setKeywordInput] = useState(keyword);

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    onSearch(keywordInput);
  };

  const hasFilters = Boolean(status || keyword);

  return (
    <div className="flex flex-wrap items-center justify-between gap-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <form onSubmit={handleSubmit} className="relative flex gap-2">
          <div className="relative w-64">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={keywordInput}
              onChange={(event) => setKeywordInput(event.target.value)}
              placeholder="搜索分类名称或编码"
              maxLength={100}
              className="pl-9"
            />
          </div>
          <Button type="submit" variant="secondary" size="sm" className="h-9">
            搜索
          </Button>
        </form>

        <Select
          value={status ?? ALL_STATUS_VALUE}
          onValueChange={(value) =>
            onStatusChange(
              value === ALL_STATUS_VALUE ? null : (value as EnableStatus),
            )
          }
        >
          <SelectTrigger className="w-32">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_STATUS_VALUE}>全部状态</SelectItem>
            {ENABLE_STATUSES.map((item) => (
              <SelectItem key={item} value={item}>
                {ENABLE_STATUS_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        {hasFilters && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={() => {
              setKeywordInput("");
              onReset();
            }}
          >
            <X className="mr-1 size-3.5" />
            重置
          </Button>
        )}
      </div>

      <AnimatePresence initial={false}>
        {selectedCount > 0 && (
          <motion.div
            key="categories-batch"
            initial={{ opacity: 0, scale: 0.97 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.97 }}
            transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
            className="admin-card flex flex-wrap items-center gap-2 rounded-xl px-3 py-1.5 text-sm"
          >
            <span className="text-muted-foreground">
              已选 {selectedCount} 项
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={submitting}
              onClick={() => onBatchStatus("ENABLED")}
            >
              批量启用
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={submitting}
              onClick={() => onBatchStatus("DISABLED")}
            >
              批量停用
            </Button>
            <Button
              type="button"
              variant="destructive"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={submitting}
              onClick={onBatchDelete}
            >
              批量删除
            </Button>
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="h-7 px-2 text-xs text-muted-foreground"
              onClick={onClearSelection}
            >
              取消
            </Button>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
