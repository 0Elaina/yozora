import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import {
  type AdminAnimeDetail,
  ANIME_REGION_LABELS,
  ANIME_REGIONS,
  ANIME_SEASON_LABELS,
  ANIME_SEASONS,
  type AnimeRegion,
  type AnimeSeason,
  animeFormSchema,
  applyApiFieldErrors,
  BROADCAST_STATUS_LABELS,
  BROADCAST_STATUSES,
  BROADCAST_WEEKDAY_LABELS,
  BROADCAST_WEEKDAYS,
  type BroadcastStatus,
  type BroadcastWeekday,
  getErrorMessage,
  normalizeAnimeAliases,
  parseOptionalIntInput,
  type SaveAnimeParams,
} from "@yozora/shared";
import { Button } from "@yozora/ui/components/button";
import { DatePicker } from "@yozora/ui/components/date-picker";
import { Input } from "@yozora/ui/components/input";
import { Label } from "@yozora/ui/components/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@yozora/ui/components/select";
import { Separator } from "@yozora/ui/components/separator";
import { Textarea } from "@yozora/ui/components/textarea";
import { Loader2, Save } from "lucide-react";
import { useCallback, useEffect, useRef, useState } from "react";
import { Controller, useForm } from "react-hook-form";
import { toast } from "sonner";
import { z } from "zod";
import { adminAnimeApi, adminQueryClient } from "@/lib/client";
import { AliasChipInput } from "./AliasChipInput";
import { AnimeImageField } from "./AnimeImageField";
import { TagMultiSelect, type TagSelectOption } from "./TagMultiSelect";

const NONE_VALUE = "__NONE__";

const animeImageValueSchema = z.object({
  fileId: z.string().nullable(),
  url: z.string().nullable(),
});

const animeEditorSchema = animeFormSchema.extend({
  cover: animeImageValueSchema,
  banner: animeImageValueSchema,
});

type AnimeEditorValues = z.infer<typeof animeEditorSchema>;

export interface CategorySelectOption {
  id: string;
  name: string;
  disabled?: boolean;
}

export interface AnimeFormProps {
  anime: AdminAnimeDetail | null;
  dataUpdatedAt?: number;
  submitDisabled?: boolean;
  categoryOptions: CategorySelectOption[];
  tagOptions: TagSelectOption[];
  onDirtyChange?: (dirty: boolean) => void;
  onCreated?: (animeId: string) => void;
}

function toFormDefaults(anime: AdminAnimeDetail | null): AnimeEditorValues {
  return {
    title: anime?.title ?? "",
    originalTitle: anime?.originalTitle ?? "",
    aliases: anime?.aliases ?? [],
    summary: anime?.summary ?? "",
    categoryId: anime?.category.id ?? "",
    tagIds: anime?.tags.map((item) => item.id) ?? [],
    studio: anime?.studio ?? "",
    region: anime?.region ?? "",
    releaseDate: anime?.releaseDate ?? "",
    releaseYear: anime?.releaseYear ? String(anime.releaseYear) : "",
    releaseSeason: anime?.releaseSeason ?? "",
    broadcastWeekday: anime?.broadcastWeekday ?? "",
    totalEpisodes: anime?.totalEpisodes ? String(anime.totalEpisodes) : "",
    broadcastStatus: anime?.broadcastStatus ?? "UPCOMING",
    cover: {
      fileId: anime?.coverFileId ?? null,
      url: anime?.coverUrl ?? null,
    },
    banner: {
      fileId: anime?.bannerFileId ?? null,
      url: anime?.bannerUrl ?? null,
    },
  };
}

export function AnimeForm({
  anime,
  dataUpdatedAt,
  submitDisabled = false,
  categoryOptions,
  tagOptions,
  onDirtyChange,
  onCreated,
}: AnimeFormProps) {
  const isEdit = Boolean(anime);
  const isPublished = anime?.publishStatus === "PUBLISHED";
  const maxPickerYear = new Date().getFullYear() + 5;

  const [awaitingPostSaveSync, setAwaitingPostSaveSync] = useState(false);
  const lastSyncedAtRef = useRef(dataUpdatedAt);

  const form = useForm<AnimeEditorValues>({
    resolver: zodResolver(animeEditorSchema),
    defaultValues: toFormDefaults(anime),
  });

  const { isDirty, dirtyFields } = form.formState;
  // 订阅 dirtyFields，供后台刷新执行 keepDirtyValues 时由 React Hook Form 精确识别已改字段
  void dirtyFields;

  const resetFromDetail = useCallback(
    (detail: AdminAnimeDetail, updatedAt: number, keepDirtyValues: boolean) => {
      lastSyncedAtRef.current = updatedAt;
      form.reset(
        toFormDefaults(detail),
        keepDirtyValues
          ? { keepDirtyValues: true, keepErrors: true }
          : undefined,
      );
      if (!keepDirtyValues) {
        setAwaitingPostSaveSync(false);
      }
    },
    [form],
  );

  useEffect(() => {
    onDirtyChange?.(isDirty || awaitingPostSaveSync);
  }, [isDirty, awaitingPostSaveSync, onDirtyChange]);

  const saveMutation = useMutation({
    meta: { silentError: true },
    mutationFn: async (values: AnimeEditorValues) => {
      if (isPublished && !values.cover.fileId) {
        throw new Error("已上架番剧不可清空封面");
      }

      const releaseDate = values.releaseDate.trim() || null;
      const releaseYear = parseOptionalIntInput(values.releaseYear);
      const totalEpisodes = parseOptionalIntInput(values.totalEpisodes);
      const aliases = normalizeAnimeAliases(values.aliases);

      const payload: SaveAnimeParams = {
        title: values.title.trim(),
        originalTitle: values.originalTitle.trim() || null,
        aliases,
        summary: values.summary.trim() || null,
        categoryId: values.categoryId,
        tagIds: values.tagIds,
        coverFileId: values.cover.fileId,
        bannerFileId: values.banner.fileId,
        studio: values.studio.trim() || null,
        region: values.region || null,
        releaseDate,
        releaseYear,
        releaseSeason: values.releaseSeason || null,
        broadcastWeekday: values.broadcastWeekday || null,
        totalEpisodes,
        broadcastStatus: values.broadcastStatus,
      };

      if (anime) {
        await adminAnimeApi.updateAnime(anime.id, payload);
        return { animeId: anime.id, created: false };
      }
      const createdId = await adminAnimeApi.createAnime(payload);
      return { animeId: createdId, created: true };
    },
    async onSuccess({ created }) {
      toast.success(created ? "番剧草稿已创建" : "番剧资料已保存");
      if (created) {
        void adminQueryClient.invalidateQueries({
          queryKey: ["admin", "animes"],
        });
        return;
      }
      await adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
    },
    onError(error) {
      const mapped = applyApiFieldErrors(error, (field, message) => {
        if (
          field === "title" ||
          field === "originalTitle" ||
          field === "aliases" ||
          field === "summary" ||
          field === "categoryId" ||
          field === "tagIds" ||
          field === "studio" ||
          field === "region" ||
          field === "releaseDate" ||
          field === "releaseYear" ||
          field === "releaseSeason" ||
          field === "broadcastWeekday" ||
          field === "totalEpisodes" ||
          field === "broadcastStatus"
        ) {
          form.setError(field, { message });
        }
      });
      if (!mapped) {
        toast.error(
          getErrorMessage(error, isEdit ? "保存番剧失败" : "创建番剧失败"),
        );
      }
    },
  });

  const summaryValue = form.watch("summary");
  const releaseDateValue = form.watch("releaseDate");
  const busy = saveMutation.isPending;
  const locked = busy || awaitingPostSaveSync;

  // 后台刷新带回新详情时保留本地已改字段并同步其余字段；保存后等待回读成功时整表重置
  useEffect(() => {
    if (!anime || dataUpdatedAt === undefined) return;
    if (busy) return;
    if (dataUpdatedAt === lastSyncedAtRef.current) return;
    resetFromDetail(anime, dataUpdatedAt, !awaitingPostSaveSync);
  }, [anime, dataUpdatedAt, busy, awaitingPostSaveSync, resetFromDetail]);

  return (
    <form
      onSubmit={form.handleSubmit((values) => {
        if (submitDisabled || awaitingPostSaveSync) return;
        const preSaveUpdateCount = anime
          ? (adminQueryClient.getQueryState([
              "admin",
              "animes",
              "detail",
              anime.id,
            ])?.dataUpdateCount ?? 0)
          : 0;
        saveMutation.mutate(values, {
          onSuccess({ animeId, created }) {
            if (created) {
              onCreated?.(animeId);
              return;
            }
            const detailState =
              adminQueryClient.getQueryState<AdminAnimeDetail>([
                "admin",
                "animes",
                "detail",
                animeId,
              ]);
            if (
              detailState?.status === "success" &&
              !detailState.isInvalidated &&
              detailState.data &&
              detailState.dataUpdateCount > preSaveUpdateCount
            ) {
              resetFromDetail(
                detailState.data,
                detailState.dataUpdatedAt,
                false,
              );
            } else {
              setAwaitingPostSaveSync(true);
            }
          },
        });
      })}
      className="space-y-6"
      noValidate
    >
      <fieldset disabled={locked} className="grid gap-6 lg:grid-cols-3">
        {/* 左栏：基础资料、分类标签与简介 */}
        <div className="space-y-6 lg:col-span-2">
          <section className="space-y-4 rounded-2xl border border-border/80 bg-card p-5 sm:p-6">
            <h2 className="text-base font-semibold">基础信息</h2>

            <div className="grid gap-4 sm:grid-cols-2">
              <div className="space-y-1.5">
                <Label htmlFor="anime-title">中文标题 *</Label>
                <Input
                  id="anime-title"
                  maxLength={120}
                  placeholder="例如：葬送的芙莉莲"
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
                <Label htmlFor="anime-original-title">原名</Label>
                <Input
                  id="anime-original-title"
                  maxLength={120}
                  placeholder="例如：葬送のフリーレン"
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
                <Label htmlFor="anime-category">所属分类 *</Label>
                <Controller
                  control={form.control}
                  name="categoryId"
                  render={({ field }) => (
                    <Select
                      value={field.value}
                      disabled={locked}
                      onValueChange={field.onChange}
                    >
                      <SelectTrigger
                        id="anime-category"
                        className="w-full"
                        aria-invalid={Boolean(form.formState.errors.categoryId)}
                      >
                        <SelectValue placeholder="请选择分类" />
                      </SelectTrigger>
                      <SelectContent>
                        {categoryOptions.map((item) => (
                          <SelectItem key={item.id} value={item.id}>
                            {item.name}
                            {item.disabled ? "（已停用）" : ""}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  )}
                />
                {form.formState.errors.categoryId && (
                  <p className="text-xs text-destructive">
                    {form.formState.errors.categoryId.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="anime-studio">制作公司</Label>
                <Input
                  id="anime-studio"
                  maxLength={64}
                  placeholder="例如：MADHOUSE"
                  aria-invalid={Boolean(form.formState.errors.studio)}
                  {...form.register("studio")}
                />
                {form.formState.errors.studio && (
                  <p className="text-xs text-destructive">
                    {form.formState.errors.studio.message}
                  </p>
                )}
              </div>
            </div>

            <div className="space-y-1.5">
              <Label>番剧别名</Label>
              <Controller
                control={form.control}
                name="aliases"
                render={({ field }) => (
                  <AliasChipInput
                    value={field.value}
                    onChange={field.onChange}
                    disabled={locked}
                  />
                )}
              />
              {form.formState.errors.aliases && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.aliases.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <Label>关联标签</Label>
              <Controller
                control={form.control}
                name="tagIds"
                render={({ field }) => (
                  <TagMultiSelect
                    options={tagOptions}
                    value={field.value}
                    onChange={field.onChange}
                    disabled={locked}
                  />
                )}
              />
              {form.formState.errors.tagIds && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.tagIds.message}
                </p>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <Label htmlFor="anime-summary">剧情简介</Label>
                <span className="font-mono text-xs text-muted-foreground">
                  {summaryValue.length}/2000
                </span>
              </div>
              <Textarea
                id="anime-summary"
                rows={6}
                maxLength={2000}
                placeholder="填写番剧剧情简介"
                aria-invalid={Boolean(form.formState.errors.summary)}
                className="max-h-72 overflow-y-auto"
                {...form.register("summary")}
              />
              {form.formState.errors.summary && (
                <p className="text-xs text-destructive">
                  {form.formState.errors.summary.message}
                </p>
              )}
            </div>
          </section>

          <section className="space-y-4 rounded-2xl border border-border/80 bg-card p-5 sm:p-6">
            <h2 className="text-base font-semibold">放送信息</h2>

            <div className="grid gap-4 sm:grid-cols-3">
              <div className="space-y-1.5">
                <Label htmlFor="anime-broadcast-status">连载状态 *</Label>
                <Controller
                  control={form.control}
                  name="broadcastStatus"
                  render={({ field }) => (
                    <Select
                      value={field.value}
                      disabled={locked}
                      onValueChange={(value) =>
                        field.onChange(value as BroadcastStatus)
                      }
                    >
                      <SelectTrigger
                        id="anime-broadcast-status"
                        className="w-full"
                      >
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        {BROADCAST_STATUSES.map((item) => (
                          <SelectItem key={item} value={item}>
                            {BROADCAST_STATUS_LABELS[item]}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  )}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="anime-region">地区</Label>
                <Controller
                  control={form.control}
                  name="region"
                  render={({ field }) => (
                    <Select
                      value={field.value || NONE_VALUE}
                      disabled={locked}
                      onValueChange={(value) =>
                        field.onChange(
                          value === NONE_VALUE ? "" : (value as AnimeRegion),
                        )
                      }
                    >
                      <SelectTrigger id="anime-region" className="w-full">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value={NONE_VALUE}>未设置</SelectItem>
                        {ANIME_REGIONS.map((item) => (
                          <SelectItem key={item} value={item}>
                            {ANIME_REGION_LABELS[item]}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  )}
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="anime-total-episodes">总集数</Label>
                <Input
                  id="anime-total-episodes"
                  inputMode="numeric"
                  maxLength={4}
                  placeholder="留空表示未定"
                  className="font-mono"
                  aria-invalid={Boolean(form.formState.errors.totalEpisodes)}
                  {...form.register("totalEpisodes")}
                />
                {form.formState.errors.totalEpisodes && (
                  <p className="text-xs text-destructive">
                    {form.formState.errors.totalEpisodes.message}
                  </p>
                )}
              </div>
            </div>

            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <div className="space-y-1.5 sm:col-span-2 lg:col-span-2">
                <Label htmlFor="anime-release-date">首播日期</Label>
                <Controller
                  control={form.control}
                  name="releaseDate"
                  render={({ field }) => (
                    <DatePicker
                      id="anime-release-date"
                      value={field.value}
                      onChange={field.onChange}
                      placeholder="选择首播日期"
                      allowClear
                      startYear={1950}
                      endYear={maxPickerYear}
                      disableFuture={false}
                      disabled={locked}
                      aria-invalid={Boolean(form.formState.errors.releaseDate)}
                    />
                  )}
                />
                {form.formState.errors.releaseDate && (
                  <p className="text-xs text-destructive">
                    {form.formState.errors.releaseDate.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="anime-release-year">首播年份</Label>
                <Input
                  id="anime-release-year"
                  inputMode="numeric"
                  maxLength={4}
                  placeholder={
                    releaseDateValue
                      ? `默认 ${releaseDateValue.slice(0, 4)}`
                      : "自动推导"
                  }
                  className="font-mono"
                  aria-invalid={Boolean(form.formState.errors.releaseYear)}
                  {...form.register("releaseYear")}
                />
                {form.formState.errors.releaseYear && (
                  <p className="text-xs text-destructive">
                    {form.formState.errors.releaseYear.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="anime-release-season">放送季度</Label>
                <Controller
                  control={form.control}
                  name="releaseSeason"
                  render={({ field }) => (
                    <Select
                      value={field.value || NONE_VALUE}
                      disabled={locked}
                      onValueChange={(value) =>
                        field.onChange(
                          value === NONE_VALUE ? "" : (value as AnimeSeason),
                        )
                      }
                    >
                      <SelectTrigger
                        id="anime-release-season"
                        className="w-full"
                      >
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        <SelectItem value={NONE_VALUE}>未设置</SelectItem>
                        {ANIME_SEASONS.map((item) => (
                          <SelectItem key={item} value={item}>
                            {ANIME_SEASON_LABELS[item]}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                  )}
                />
              </div>
            </div>

            <div className="max-w-xs space-y-1.5">
              <Label htmlFor="anime-weekday">周更星期</Label>
              <Controller
                control={form.control}
                name="broadcastWeekday"
                render={({ field }) => (
                  <Select
                    value={field.value || NONE_VALUE}
                    disabled={locked}
                    onValueChange={(value) =>
                      field.onChange(
                        value === NONE_VALUE ? "" : (value as BroadcastWeekday),
                      )
                    }
                  >
                    <SelectTrigger id="anime-weekday" className="w-full">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      <SelectItem value={NONE_VALUE}>未设置</SelectItem>
                      {BROADCAST_WEEKDAYS.map((item) => (
                        <SelectItem key={item} value={item}>
                          {BROADCAST_WEEKDAY_LABELS[item]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                )}
              />
            </div>
          </section>
        </div>

        {/* 右栏：封面图与头图 */}
        <div className="space-y-6">
          <section className="space-y-5 rounded-2xl border border-border/80 bg-card p-5 sm:p-6">
            <div>
              <h2 className="text-base font-semibold">视觉素材</h2>
              <p className="mt-1 text-xs text-muted-foreground">
                支持 JPG、PNG、WebP，单张不超过 10 MB
              </p>
            </div>

            <Controller
              control={form.control}
              name="cover"
              render={({ field }) => (
                <AnimeImageField
                  label="封面图"
                  hint="3:4 竖版 · 上架必填"
                  value={field.value}
                  onChange={field.onChange}
                  aspect={3 / 4}
                  previewClassName="aspect-3/4 w-44"
                  maxDimension={1200}
                  fileNameBase="anime-cover"
                  allowRemove={!isPublished}
                  removeDisabledHint="已上架番剧不可清空封面，可直接更换新封面"
                  disabled={locked}
                />
              )}
            />

            <Separator />

            <Controller
              control={form.control}
              name="banner"
              render={({ field }) => (
                <AnimeImageField
                  label="详情页头图"
                  hint="16:9 横版 · 选填"
                  value={field.value}
                  onChange={field.onChange}
                  aspect={16 / 9}
                  previewClassName="aspect-video w-full"
                  maxDimension={1920}
                  fileNameBase="anime-banner"
                  disabled={locked}
                />
              )}
            />
          </section>
        </div>
      </fieldset>

      <div className="flex items-center justify-end gap-3 border-t border-border/70 pt-4">
        <Button type="submit" disabled={locked || submitDisabled}>
          {busy ? (
            <Loader2 className="mr-2 size-4 animate-spin" />
          ) : (
            <Save className="mr-2 size-4" />
          )}
          {isEdit ? "保存资料" : "创建草稿"}
        </Button>
      </div>
    </form>
  );
}
