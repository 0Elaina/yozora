import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AdminTag,
  applyApiFieldErrors,
  getErrorMessage,
  parseSortOrderInput,
  type TagFormValues,
  tagFormSchema,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import { Switch } from "@yozora/ui/components/switch";
import { Loader2 } from "lucide-react";
import { useEffect } from "react";
import { Controller, useForm } from "react-hook-form";
import { toast } from "sonner";
import { adminQueryClient, adminTagApi } from "@/lib/client";

export interface TagFormDialogProps {
  open: boolean;
  tag: AdminTag | null;
  onOpenChange: (open: boolean) => void;
}

export function TagFormDialog({ open, tag, onOpenChange }: TagFormDialogProps) {
  const isEdit = Boolean(tag);

  const form = useForm<TagFormValues>({
    resolver: zodResolver(tagFormSchema),
    defaultValues: {
      name: "",
      featured: false,
      sortOrder: "0",
    },
  });

  useEffect(() => {
    if (!open) return;
    form.reset({
      name: tag?.name ?? "",
      featured: tag?.featured ?? false,
      sortOrder: String(tag?.sortOrder ?? 0),
    });
  }, [open, tag, form]);

  const saveMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: TagFormValues) => {
      const payload = {
        name: values.name.trim(),
        featured: values.featured,
        sortOrder: parseSortOrderInput(values.sortOrder),
      };
      if (tag) {
        await adminTagApi.updateTag(tag.id, payload);
      } else {
        await adminTagApi.createTag(payload);
      }
    },
    onSuccess() {
      void adminQueryClient.invalidateQueries({ queryKey: ["admin", "tags"] });
      toast.success(isEdit ? "标签已更新" : "标签已创建");
      onOpenChange(false);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "name" || field === "sortOrder") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        toast.error(
          getErrorMessage(error, isEdit ? "更新标签失败" : "创建标签失败"),
        );
      }
    },
  });

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && saveMutation.isPending) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent
        className="sm:max-w-md"
        showCloseButton={!saveMutation.isPending}
        onEscapeKeyDown={(event) => {
          if (saveMutation.isPending) event.preventDefault();
        }}
        onInteractOutside={(event) => {
          if (saveMutation.isPending) event.preventDefault();
        }}
      >
        <DialogHeader>
          <DialogTitle>{isEdit ? "编辑标签" : "新增标签"}</DialogTitle>
        </DialogHeader>

        <form
          onSubmit={form.handleSubmit((values) => saveMutation.mutate(values))}
          className="space-y-4"
          noValidate
        >
          <fieldset disabled={saveMutation.isPending} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="tag-name">标签名称</Label>
              <Input
                id="tag-name"
                maxLength={32}
                placeholder="例如：日常、奇幻、原创"
                aria-invalid={Boolean(form.formState.errors.name)}
                {...form.register("name")}
              />
              {form.formState.errors.name && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.name.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="tag-sort-order">排序权重</Label>
              <Input
                id="tag-sort-order"
                inputMode="numeric"
                maxLength={5}
                placeholder="0"
                className="font-mono"
                aria-invalid={Boolean(form.formState.errors.sortOrder)}
                {...form.register("sortOrder")}
              />
              <p className="text-xs text-muted-foreground">
                范围 0~99999，数值越小排序越靠前
              </p>
              {form.formState.errors.sortOrder && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.sortOrder.message}
                </p>
              )}
            </div>

            <div className="flex items-center justify-between rounded-lg border border-border/70 bg-muted/35 px-3.5 py-2.5">
              <div>
                <Label htmlFor="tag-featured" className="cursor-pointer">
                  推荐标签
                </Label>
                <p className="text-xs text-muted-foreground">
                  优先展示在用户端热门筛选与推荐标签栏
                </p>
              </div>
              <Controller
                control={form.control}
                name="featured"
                render={({ field }) => (
                  <Switch
                    id="tag-featured"
                    checked={field.value}
                    disabled={saveMutation.isPending}
                    onCheckedChange={field.onChange}
                  />
                )}
              />
            </div>
          </fieldset>

          <DialogFooter className="pt-2">
            <Button
              type="button"
              variant="outline"
              disabled={saveMutation.isPending}
              onClick={() => onOpenChange(false)}
            >
              取消
            </Button>
            <Button type="submit" disabled={saveMutation.isPending}>
              {saveMutation.isPending && (
                <Loader2 className="mr-2 size-4 animate-spin" />
              )}
              {isEdit ? "保存修改" : "创建"}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
