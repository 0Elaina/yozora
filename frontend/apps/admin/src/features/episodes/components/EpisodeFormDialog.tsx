import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import {
  type AdminEpisodeDetail,
  API_CODES,
  applyApiFieldErrors,
  EPISODE_NUMBER_MAX_LENGTH,
  EPISODE_SUMMARY_MAX_LENGTH,
  EPISODE_TITLE_MAX_LENGTH,
  EPISODE_TYPE_LABELS,
  EPISODE_TYPES,
  type EpisodeFormValues,
  type EpisodeType,
  episodeFormSchema,
  getErrorMessage,
  isApiError,
  parseOptionalIntInput,
  type SaveEpisodeParams,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { DatePicker } from "@yozora/ui/components/date-picker";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@yozora/ui/components/dialog";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import { Textarea } from "@yozora/ui/components/textarea";
import { AlertCircle, Loader2 } from "lucide-react";
import { useEffect, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { toast } from "sonner";
import { adminEpisodeApi, adminQueryClient } from "@/lib/client";

export interface EpisodeFormDialogProps {
  open: boolean;
  animeId: string;
  episodeId: string | null;
  onOpenChange: (open: boolean) => void;
}

function toEpisodeDefaults(
  episode: AdminEpisodeDetail | null,
): EpisodeFormValues {
  return {
    episodeType: episode?.episodeType ?? "MAIN",
    episodeNumber: episode?.episodeNumber ?? "",
    title: episode?.title ?? "",
    originalTitle: episode?.originalTitle ?? "",
    summary: episode?.summary ?? "",
    airDate: episode?.airDate ?? "",
    sortOrder: episode ? String(episode.sortOrder) : "",
  };
}

interface EpisodeDialogFormProps {
  animeId: string;
  episode: AdminEpisodeDetail | null;
  onPendingChange: (pending: boolean) => void;
  onClose: () => void;
}

function EpisodeDialogForm({
  animeId,
  episode,
  onPendingChange,
  onClose,
}: EpisodeDialogFormProps) {
  const isEdit = Boolean(episode);
  const maxPickerYear = new Date().getFullYear() + 5;

  const form = useForm<EpisodeFormValues>({
    resolver: zodResolver(episodeFormSchema),
    defaultValues: toEpisodeDefaults(episode),
  });

  const saveMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: EpisodeFormValues) => {
      const payload: SaveEpisodeParams = {
        episodeType: values.episodeType,
        episodeNumber: values.episodeNumber.trim(),
        title: values.title.trim() || null,
        originalTitle: values.originalTitle.trim() || null,
        summary: values.summary.trim() || null,
        airDate: values.airDate.trim() || null,
        sortOrder: parseOptionalIntInput(values.sortOrder),
      };

      if (episode) {
        await adminEpisodeApi.updateEpisode(episode.id, payload);
      } else {
        await adminEpisodeApi.createEpisode(animeId, payload);
      }
    },
    onSuccess() {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "episodes", "list", animeId],
      });
      if (episode) {
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "episodes", "detail", episode.id],
        });
      }
      toast.success(isEdit ? "分集资料已保存" : "分集草稿已创建");
      onClose();
    },
    onError(error) {
      if (
        isApiError(error) &&
        error.code === API_CODES.EPISODE_NUMBER_ALREADY_EXISTS
      ) {
        form.setError("episodeNumber", { message: error.message });
        return;
      }
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (
          field === "episodeType" ||
          field === "episodeNumber" ||
          field === "title" ||
          field === "originalTitle" ||
          field === "summary" ||
          field === "airDate" ||
          field === "sortOrder"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        toast.error(
          getErrorMessage(error, isEdit ? "更新分集失败" : "创建分集失败"),
        );
      }
    },
  });

  useEffect(() => {
    onPendingChange(saveMutation.isPending);
    return () => {
      onPendingChange(false);
    };
  }, [saveMutation.isPending, onPendingChange]);

  const busy = saveMutation.isPending;
  const summaryValue = form.watch("summary");

  return (
    <form
      onSubmit={form.handleSubmit((values) => saveMutation.mutate(values))}
      className="space-y-4"
      noValidate
    >
      <fieldset disabled={busy} className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <Label htmlFor="episode-type">分集类型 *</Label>
            <Controller
              control={form.control}
              name="episodeType"
              render={({ field }) => (
                <Select
                  value={field.value}
                  disabled={busy}
                  onValueChange={(value) =>
                    field.onChange(value as EpisodeType)
                  }
                >
                  <SelectTrigger id="episode-type" className="w-full">
                    <SelectValue />
                  </SelectTrigger>
                  <SelectContent>
                    {EPISODE_TYPES.map((item) => (
                      <SelectItem key={item} value={item}>
                        {EPISODE_TYPE_LABELS[item]}
                      </SelectItem>
                    ))}
                  </SelectContent>
                </Select>
              )}
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="episode-number">分集编号 *</Label>
            <Input
              id="episode-number"
              maxLength={EPISODE_NUMBER_MAX_LENGTH}
              placeholder="例如：1、12.5、OVA1"
              className="font-mono"
              aria-invalid={Boolean(form.formState.errors.episodeNumber)}
              {...form.register("episodeNumber")}
            />
            {form.formState.errors.episodeNumber && (
              <p className="text-xs text-destructive">
                {form.formState.errors.episodeNumber.message}
              </p>
            )}
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <Label htmlFor="episode-title">分集标题</Label>
            <Input
              id="episode-title"
              maxLength={EPISODE_TITLE_MAX_LENGTH}
              placeholder="例如：冒险的终点"
              aria-invalid={Boolean(form.formState.errors.title)}
              {...form.register("title")}
            />
            {form.formState.errors.title && (
              <p className="text-xs text-destructive">
                {form.formState.errors.title.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="episode-original-title">分集原名</Label>
            <Input
              id="episode-original-title"
              maxLength={EPISODE_TITLE_MAX_LENGTH}
              placeholder="例如：冒険の終わり"
              aria-invalid={Boolean(form.formState.errors.originalTitle)}
              {...form.register("originalTitle")}
            />
            {form.formState.errors.originalTitle && (
              <p className="text-xs text-destructive">
                {form.formState.errors.originalTitle.message}
              </p>
            )}
          </div>
        </div>

        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-1.5">
            <Label htmlFor="episode-air-date">首播日期</Label>
            <Controller
              control={form.control}
              name="airDate"
              render={({ field }) => (
                <DatePicker
                  id="episode-air-date"
                  value={field.value}
                  onChange={field.onChange}
                  placeholder="选择首播日期"
                  allowClear
                  startYear={1950}
                  endYear={maxPickerYear}
                  disableFuture={false}
                  disabled={busy}
                  aria-invalid={Boolean(form.formState.errors.airDate)}
                />
              )}
            />
            {form.formState.errors.airDate && (
              <p className="text-xs text-destructive">
                {form.formState.errors.airDate.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="episode-sort-order">排序权重</Label>
            <Input
              id="episode-sort-order"
              inputMode="numeric"
              maxLength={5}
              placeholder={isEdit ? "留空沿用原值" : "留空按 +10 自动顺延"}
              className="font-mono"
              aria-invalid={Boolean(form.formState.errors.sortOrder)}
              {...form.register("sortOrder")}
            />
            {form.formState.errors.sortOrder && (
              <p className="text-xs text-destructive">
                {form.formState.errors.sortOrder.message}
              </p>
            )}
          </div>
        </div>

        <div className="space-y-1.5">
          <div className="flex items-center justify-between">
            <Label htmlFor="episode-summary">分集简介</Label>
            <span className="font-mono text-xs text-muted-foreground">
              {summaryValue.length}/{EPISODE_SUMMARY_MAX_LENGTH}
            </span>
          </div>
          <Textarea
            id="episode-summary"
            rows={4}
            maxLength={EPISODE_SUMMARY_MAX_LENGTH}
            placeholder="选填，填写单集剧情简介"
            aria-invalid={Boolean(form.formState.errors.summary)}
            className="max-h-44 overflow-y-auto"
            {...form.register("summary")}
          />
          {form.formState.errors.summary && (
            <p className="text-xs text-destructive">
              {form.formState.errors.summary.message}
            </p>
          )}
        </div>
      </fieldset>

      <DialogFooter>
        <Button
          type="button"
          variant="outline"
          disabled={busy}
          onClick={onClose}
        >
          取消
        </Button>
        <Button type="submit" disabled={busy}>
          {busy && <Loader2 className="mr-2 size-4 animate-spin" />}
          {isEdit ? "保存修改" : "创建草稿"}
        </Button>
      </DialogFooter>
    </form>
  );
}

function EpisodeEditLoader({
  animeId,
  episodeId,
  onPendingChange,
  onClose,
}: {
  animeId: string;
  episodeId: string;
  onPendingChange: (pending: boolean) => void;
  onClose: () => void;
}) {
  const [hydrated, setHydrated] = useState(false);

  const detailQuery = useQuery({
    queryKey: ["admin", "episodes", "detail", episodeId],
    queryFn: () => adminEpisodeApi.getEpisodeDetail(episodeId),
    staleTime: 0,
    refetchOnMount: "always",
  });

  const fetchedSuccess =
    detailQuery.isFetchedAfterMount &&
    detailQuery.isSuccess &&
    detailQuery.data?.id === episodeId;
  const ready = hydrated || fetchedSuccess;
  const failed =
    !ready &&
    (detailQuery.isPaused ||
      (detailQuery.isFetchedAfterMount && !detailQuery.isFetching));

  useEffect(() => {
    if (fetchedSuccess) {
      setHydrated(true);
    }
  }, [fetchedSuccess]);

  if (!ready) {
    if (failed) {
      return (
        <StateView
          icon={<AlertCircle className="size-5" />}
          title={
            isApiError(detailQuery.error) &&
            detailQuery.error.code === API_CODES.EPISODE_NOT_FOUND
              ? "分集不存在或已删除"
              : "加载分集详情失败"
          }
          description="请关闭或重试后再编辑"
          action={
            <div className="flex items-center gap-2">
              <Button type="button" variant="outline" onClick={onClose}>
                关闭
              </Button>
              <Button type="button" onClick={() => void detailQuery.refetch()}>
                重新加载
              </Button>
            </div>
          }
        />
      );
    }

    return (
      <div className="space-y-4 py-2">
        <div className="grid gap-4 sm:grid-cols-2">
          <Skeleton className="h-10 w-full" />
          <Skeleton className="h-10 w-full" />
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Skeleton className="h-10 w-full" />
          <Skeleton className="h-10 w-full" />
        </div>
        <Skeleton className="h-24 w-full" />
      </div>
    );
  }

  return (
    <EpisodeDialogForm
      key={detailQuery.data?.id ?? episodeId}
      animeId={animeId}
      episode={detailQuery.data ?? null}
      onPendingChange={onPendingChange}
      onClose={onClose}
    />
  );
}

/** 分集新增与编辑弹窗：编辑模式每次打开先拉取含简介的最新详情成功后再挂载表单 */
export function EpisodeFormDialog({
  open,
  animeId,
  episodeId,
  onOpenChange,
}: EpisodeFormDialogProps) {
  const isEdit = Boolean(episodeId);
  const [submitting, setSubmitting] = useState(false);

  return (
    <Dialog
      open={open}
      onOpenChange={(nextOpen) => {
        if (!nextOpen && submitting) return;
        onOpenChange(nextOpen);
      }}
    >
      <DialogContent
        className="max-h-[85vh] overflow-y-auto sm:max-w-lg"
        showCloseButton={!submitting}
        onEscapeKeyDown={(event) => {
          if (submitting) event.preventDefault();
        }}
        onInteractOutside={(event) => {
          if (submitting) event.preventDefault();
        }}
      >
        <DialogHeader>
          <DialogTitle>{isEdit ? "编辑分集" : "新增分集"}</DialogTitle>
          <DialogDescription>
            {isEdit
              ? "修改分集基础资料与排序权重；同类型下分集编号须唯一。"
              : "新分集默认保存为草稿，可随时在列表中上架。"}
          </DialogDescription>
        </DialogHeader>

        {open &&
          (episodeId ? (
            <EpisodeEditLoader
              key={episodeId}
              animeId={animeId}
              episodeId={episodeId}
              onPendingChange={setSubmitting}
              onClose={() => onOpenChange(false)}
            />
          ) : (
            <EpisodeDialogForm
              key="create"
              animeId={animeId}
              episode={null}
              onPendingChange={setSubmitting}
              onClose={() => onOpenChange(false)}
            />
          ))}
      </DialogContent>
    </Dialog>
  );
}
