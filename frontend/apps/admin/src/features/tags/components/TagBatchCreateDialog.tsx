import { useMutation } from "@tanstack/react-query";
import {
  type BatchCreateTagsResult,
  parseBatchTagNames,
  TAG_BATCH_CREATE_LIMIT,
  TAG_NAME_MAX_LENGTH,
} from "@yozora/shared";
import { Badge } from "@yozora/ui/components/badge";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { Label } from "@yozora/ui/components/label";
import { Textarea } from "@yozora/ui/components/textarea";
import { CheckCircle2, Loader2 } from "lucide-react";
import { type FormEvent, useEffect, useMemo, useState } from "react";
import { toast } from "sonner";
import { adminQueryClient, adminTagApi } from "@/lib/client";

export interface TagBatchCreateDialogProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

export function TagBatchCreateDialog({
  open,
  onOpenChange,
}: TagBatchCreateDialogProps) {
  const [rawText, setRawText] = useState("");
  const [result, setResult] = useState<BatchCreateTagsResult | null>(null);

  useEffect(() => {
    if (!open) return;
    setRawText("");
    setResult(null);
  }, [open]);

  const parsed = useMemo(() => parseBatchTagNames(rawText), [rawText]);

  const overLimit = parsed.names.length > TAG_BATCH_CREATE_LIMIT;
  const hasTooLong = parsed.tooLongNames.length > 0;
  const canSubmit = parsed.names.length > 0 && !overLimit && !hasTooLong;

  const batchMutation = useMutation({
    mutationFn: (names: string[]) => adminTagApi.batchCreateTags(names),
    onSuccess(data) {
      void adminQueryClient.invalidateQueries({ queryKey: ["admin", "tags"] });
      if (data.skippedNames.length === 0) {
        toast.success(`已新增 ${data.createdCount} 个标签`);
        onOpenChange(false);
      } else {
        setResult(data);
        toast.success(
          `新增 ${data.createdCount} 个，跳过 ${data.skippedNames.length} 个已存在标签`,
        );
      }
    },
  });

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    if (!canSubmit || batchMutation.isPending) return;
    batchMutation.mutate(parsed.names);
  };

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && batchMutation.isPending) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent
        className="max-h-[85vh] overflow-y-auto sm:max-w-lg"
        showCloseButton={!batchMutation.isPending}
        onEscapeKeyDown={(event) => {
          if (batchMutation.isPending) event.preventDefault();
        }}
        onInteractOutside={(event) => {
          if (batchMutation.isPending) event.preventDefault();
        }}
      >
        <DialogHeader>
          <DialogTitle>批量新增标签</DialogTitle>
          <DialogDescription>
            支持按换行或中英文逗号分隔，单次最多 {TAG_BATCH_CREATE_LIMIT}{" "}
            个；新标签默认启用且为普通标签，已存在项自动跳过。
          </DialogDescription>
        </DialogHeader>

        {result ? (
          <div className="space-y-4">
            <div className="flex items-start gap-2.5 rounded-lg border border-border/80 bg-muted/40 p-3.5 text-sm">
              <CheckCircle2 className="mt-0.5 size-4 shrink-0 text-primary" />
              <div className="space-y-2">
                <p className="font-medium text-foreground">
                  已新增 {result.createdCount} 个标签，跳过{" "}
                  {result.skippedNames.length} 个已存在项
                </p>
                <div className="flex max-h-48 flex-wrap gap-1.5 overflow-y-auto pr-1">
                  {result.skippedNames.map((name) => (
                    <Badge key={name} variant="secondary">
                      {name}
                    </Badge>
                  ))}
                </div>
              </div>
            </div>
            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  setRawText("");
                  setResult(null);
                }}
              >
                继续添加
              </Button>
              <Button type="button" onClick={() => onOpenChange(false)}>
                完成
              </Button>
            </DialogFooter>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            <fieldset disabled={batchMutation.isPending} className="space-y-2">
              <div className="flex items-center justify-between">
                <Label htmlFor="batch-tags-input">标签列表</Label>
                <span
                  className={`font-mono text-xs ${overLimit ? "text-destructive" : "text-muted-foreground"}`}
                >
                  {parsed.names.length}/{TAG_BATCH_CREATE_LIMIT}
                  {parsed.duplicateCount > 0 &&
                    `（已去重 ${parsed.duplicateCount}）`}
                </span>
              </div>
              <Textarea
                id="batch-tags-input"
                rows={6}
                placeholder={"日常\n奇幻\n治愈, 校园"}
                value={rawText}
                onChange={(event) => setRawText(event.target.value)}
                aria-invalid={overLimit || hasTooLong}
                className="max-h-60 overflow-y-auto"
              />
              {overLimit && (
                <p className="text-xs text-destructive">
                  单次最多新增 {TAG_BATCH_CREATE_LIMIT} 个标签，请删减后重试
                </p>
              )}
              {hasTooLong && (
                <p className="text-xs text-destructive">
                  存在超过 {TAG_NAME_MAX_LENGTH} 字符的标签：
                  {parsed.tooLongNames.slice(0, 3).join("、")}
                  {parsed.tooLongNames.length > 3 &&
                    ` 等 ${parsed.tooLongNames.length} 项`}
                </p>
              )}
            </fieldset>

            <DialogFooter>
              <Button
                type="button"
                variant="outline"
                disabled={batchMutation.isPending}
                onClick={() => onOpenChange(false)}
              >
                取消
              </Button>
              <Button
                type="submit"
                disabled={!canSubmit || batchMutation.isPending}
              >
                {batchMutation.isPending && (
                  <Loader2 className="mr-2 size-4 animate-spin" />
                )}
                提交新增
              </Button>
            </DialogFooter>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
