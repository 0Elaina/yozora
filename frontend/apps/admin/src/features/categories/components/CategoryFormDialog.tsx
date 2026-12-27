import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AdminCategory,
  applyApiFieldErrors,
  type CategoryFormValues,
  categoryFormSchema,
  getErrorMessage,
  parseSortOrderInput,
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
import { Loader2 } from "lucide-react";
import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { adminCategoryApi, adminQueryClient } from "@/lib/client";

export interface CategoryFormDialogProps {
  open: boolean;
  category: AdminCategory | null;
  onOpenChange: (open: boolean) => void;
}

export function CategoryFormDialog({
  open,
  category,
  onOpenChange,
}: CategoryFormDialogProps) {
  const isEdit = Boolean(category);

  const form = useForm<CategoryFormValues>({
    resolver: zodResolver(categoryFormSchema),
    defaultValues: {
      code: "",
      name: "",
      sortOrder: "0",
    },
  });

  useEffect(() => {
    if (!open) return;
    form.reset({
      code: category?.code ?? "",
      name: category?.name ?? "",
      sortOrder: String(category?.sortOrder ?? 0),
    });
  }, [open, category, form]);

  const saveMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: CategoryFormValues) => {
      const payload = {
        code: values.code.trim(),
        name: values.name.trim(),
        sortOrder: parseSortOrderInput(values.sortOrder),
      };
      if (category) {
        await adminCategoryApi.updateCategory(category.id, payload);
      } else {
        await adminCategoryApi.createCategory(payload);
      }
    },
    onSuccess() {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "categories"],
      });
      toast.success(isEdit ? "分类已更新" : "分类已创建");
      onOpenChange(false);
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (field === "code" || field === "name" || field === "sortOrder") {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        toast.error(
          getErrorMessage(error, isEdit ? "更新分类失败" : "创建分类失败"),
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
          <DialogTitle>{isEdit ? "编辑分类" : "新增分类"}</DialogTitle>
        </DialogHeader>

        <form
          onSubmit={form.handleSubmit((values) => saveMutation.mutate(values))}
          className="space-y-4"
          noValidate
        >
          <fieldset disabled={saveMutation.isPending} className="space-y-4">
            <div className="space-y-1.5">
              <Label htmlFor="category-name">分类名称</Label>
              <Input
                id="category-name"
                maxLength={32}
                placeholder="例如：TV动画"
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
              <Label htmlFor="category-code">分类编码</Label>
              <Input
                id="category-code"
                maxLength={32}
                placeholder="例如：tv、movie、ova"
                className="font-mono"
                aria-invalid={Boolean(form.formState.errors.code)}
                {...form.register("code")}
              />
              <p className="text-xs text-muted-foreground">
                仅支持小写字母、数字和连字符，全站唯一
              </p>
              {form.formState.errors.code && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.code.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="category-sort-order">排序权重</Label>
              <Input
                id="category-sort-order"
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
