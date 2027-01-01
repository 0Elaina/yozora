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

const ALL_VALUE = "ALL";

export interface TagsToolbarProps {
  keyword: string;
  status: EnableStatus | undefined;
  featured: boolean | undefined;
  selectedCount: number;
  submitting: boolean;
  onSearch: (keyword: string) => void;
  onStatusChange: (status: EnableStatus | null) => void;
  onFeaturedChange: (featured: boolean | null) => void;
  onReset: () => void;
  onBatchStatus: (targetStatus: EnableStatus) => void;
  onBatchFeatured: (featured: boolean) => void;
  onBatchDelete: () => void;
  onClearSelection: () => void;
}

export function TagsToolbar({
  keyword,
  status,
  featured,
  selectedCount,
  submitting,
  onSearch,
  onStatusChange,
  onFeaturedChange,
  onReset,
  onBatchStatus,
  onBatchFeatured,
  onBatchDelete,
  onClearSelection,
}: TagsToolbarProps) {
  const [keywordInput, setKeywordInput] = useState(keyword);

  useEffect(() => {
    setKeywordInput(keyword);
  }, [keyword]);

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    onSearch(keywordInput);
  };

  const featuredValue =
    featured === undefined ? ALL_VALUE : featured ? "true" : "false";
  const hasFilters = Boolean(status || featured !== undefined || keyword);

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <form onSubmit={handleSubmit} className="relative flex gap-2">
          <div className="relative w-64">
            <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" />
            <Input
              value={keywordInput}
              onChange={(event) => setKeywordInput(event.target.value)}
              placeholder="搜索标签名称"
              maxLength={100}
              className="pl-9"
            />
          </div>
          <Button type="submit" variant="secondary" size="sm" className="h-9">
            搜索
          </Button>
        </form>

        <Select
          value={status ?? ALL_VALUE}
          onValueChange={(value) =>
            onStatusChange(value === ALL_VALUE ? null : (value as EnableStatus))
          }
        >
          <SelectTrigger className="w-32">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部状态</SelectItem>
            {ENABLE_STATUSES.map((item) => (
              <SelectItem key={item} value={item}>
                {ENABLE_STATUS_LABELS[item]}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>

        <Select
          value={featuredValue}
          onValueChange={(value) =>
            onFeaturedChange(value === ALL_VALUE ? null : value === "true")
          }
        >
          <SelectTrigger className="w-32">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            <SelectItem value={ALL_VALUE}>全部类型</SelectItem>
            <SelectItem value="true">推荐标签</SelectItem>
            <SelectItem value="false">普通标签</SelectItem>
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
            key="tags-batch"
            initial={{ opacity: 0, y: -6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -4 }}
            transition={{ duration: 0.16, ease: [0.22, 1, 0.36, 1] }}
            className="admin-card flex flex-wrap items-center gap-2 rounded-xl px-3.5 py-2 text-sm"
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
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={submitting}
              onClick={() => onBatchFeatured(true)}
            >
              设为推荐
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-7 px-2.5 text-xs"
              disabled={submitting}
              onClick={() => onBatchFeatured(false)}
            >
              取消推荐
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
