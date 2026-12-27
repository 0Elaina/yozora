import { useMutation, useQuery } from "@tanstack/react-query";
import {
  API_CODES,
  isApiError,
  type ManageablePublishStatus,
} from "@yozora/shared";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { Skeleton } from "@yozora/ui/components/skeleton";
import { StateView } from "@yozora/ui/components/state-view";
import {
  AlertCircle,
  ArrowDownToLine,
  ArrowLeft,
  ArrowUpFromLine,
} from "lucide-react";
import { useEffect, useMemo, useState } from "react";
import { Link, useNavigate, useParams } from "react-router";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/ConfirmDialog";
import {
  adminAnimeApi,
  adminQueryClient,
  publicCategoryApi,
  publicTagApi,
} from "@/lib/client";
import {
  BroadcastStatusBadge,
  PublishStatusBadge,
} from "./components/AnimeBadges";
import { AnimeForm, type CategorySelectOption } from "./components/AnimeForm";
import type { TagSelectOption } from "./components/TagMultiSelect";

export function AnimeEditPage() {
  const { animeId } = useParams();
  const navigate = useNavigate();
  const isEdit = Boolean(animeId);

  const [formDirty, setFormDirty] = useState(false);
  const [hydratedId, setHydratedId] = useState<string | null>(null);
  const [pendingStatus, setPendingStatus] =
    useState<ManageablePublishStatus | null>(null);

  useEffect(() => {
    void animeId;
    setFormDirty(false);
  }, [animeId]);

  const animeQuery = useQuery({
    queryKey: ["admin", "animes", "detail", animeId],
    queryFn: () => adminAnimeApi.getAnimeDetail(animeId as string),
    enabled: isEdit,
    staleTime: 0,
    refetchOnMount: "always",
  });

  const fetchedCurrentSuccess =
    isEdit &&
    animeQuery.isFetchedAfterMount &&
    animeQuery.isSuccess &&
    animeQuery.data?.id === animeId;
  const isDetailReady =
    !isEdit || hydratedId === animeId || fetchedCurrentSuccess;

  useEffect(() => {
    if (fetchedCurrentSuccess && animeId) {
      setHydratedId(animeId);
    }
  }, [fetchedCurrentSuccess, animeId]);

  const categoriesQuery = useQuery({
    queryKey: ["admin", "categories", "public-options"],
    queryFn: () => publicCategoryApi.listCategories(),
  });

  const tagsQuery = useQuery({
    queryKey: ["admin", "tags", "public-options"],
    queryFn: () => publicTagApi.listTags(),
  });

  const categoryOptions = useMemo<CategorySelectOption[]>(() => {
    const enabledList = (categoriesQuery.data ?? []).map((item) => ({
      id: item.id,
      name: item.name,
    }));
    const current = animeQuery.data?.category;
    if (current && !enabledList.some((item) => item.id === current.id)) {
      return [
        {
          id: current.id,
          name: current.name,
          disabled: categoriesQuery.isSuccess,
        },
        ...enabledList,
      ];
    }
    return enabledList;
  }, [categoriesQuery.data, categoriesQuery.isSuccess, animeQuery.data]);

  const tagOptions = useMemo<TagSelectOption[]>(() => {
    const enabledList = (tagsQuery.data ?? []).map((item) => ({
      id: item.id,
      name: item.name,
      featured: item.featured,
    }));
    const enabledSet = new Set(enabledList.map((item) => item.id));
    const disabledBound = (animeQuery.data?.tags ?? [])
      .filter((tag) => !enabledSet.has(tag.id))
      .map((tag) => ({
        id: tag.id,
        name: tag.name,
        disabled: tagsQuery.isSuccess,
      }));
    return [...enabledList, ...disabledBound];
  }, [tagsQuery.data, tagsQuery.isSuccess, animeQuery.data]);

  const publishMutation = useMutation({
    mutationFn: (targetStatus: ManageablePublishStatus) =>
      adminAnimeApi.updatePublishStatus(animeId as string, targetStatus),
    onSuccess(_data, targetStatus) {
      void adminQueryClient.invalidateQueries({
        queryKey: ["admin", "animes"],
      });
      toast.success(targetStatus === "PUBLISHED" ? "番剧已上架" : "番剧已下架");
    },
    onSettled() {
      setPendingStatus(null);
    },
  });

  if (isEdit && !isDetailReady) {
    const initialFailed =
      animeQuery.isPaused ||
      (animeQuery.isFetchedAfterMount && !animeQuery.isFetching);
    if (!initialFailed) {
      return (
        <div className="space-y-6">
          <Skeleton className="h-8 w-56" />
          <div className="grid gap-6 lg:grid-cols-3">
            <Skeleton className="h-96 rounded-2xl lg:col-span-2" />
            <Skeleton className="h-96 rounded-2xl" />
          </div>
        </div>
      );
    }

    const notFound =
      isApiError(animeQuery.error) &&
      animeQuery.error.code === API_CODES.ANIME_NOT_FOUND;
    return (
      <StateView
        icon={<AlertCircle className="size-5" />}
        title={notFound ? "番剧不存在或已删除" : "加载番剧资料失败"}
        description={notFound ? "请返回番剧列表查看其他条目" : "请稍后重试"}
        action={
          <div className="flex items-center gap-2">
            <Button variant="outline" asChild>
              <Link to="/animes">返回番剧列表</Link>
            </Button>
            {!notFound && (
              <Button onClick={() => void animeQuery.refetch()}>
                重新加载
              </Button>
            )}
          </div>
        }
      />
    );
  }

  const anime = isEdit ? (animeQuery.data ?? null) : null;
  const isPublished = anime?.publishStatus === "PUBLISHED";
  const optionsError = categoriesQuery.isError || tagsQuery.isError;

  const handleRequestPublish = (targetStatus: ManageablePublishStatus) => {
    if (targetStatus === "PUBLISHED" && !anime?.coverFileId) {
      toast.error("上架前请先上传并保存封面图");
      return;
    }
    setPendingStatus(targetStatus);
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <Button variant="ghost" size="sm" asChild className="-ml-2">
            <Link to="/animes">
              <ArrowLeft className="mr-1 size-4" />
              返回
            </Link>
          </Button>
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            {anime ? anime.title : "新增番剧"}
          </h1>
          {anime && (
            <div className="flex items-center gap-1.5">
              <PublishStatusBadge status={anime.publishStatus} />
              <BroadcastStatusBadge status={anime.broadcastStatus} />
            </div>
          )}
        </div>

        {anime && (
          <div className="flex items-center gap-2.5">
            {formDirty && !animeQuery.isError && !animeQuery.isPaused && (
              <span className="text-xs text-muted-foreground">
                有未保存修改，保存后可上下架
              </span>
            )}
            {isPublished ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={
                  formDirty ||
                  animeQuery.isFetching ||
                  animeQuery.isError ||
                  animeQuery.isPaused ||
                  publishMutation.isPending
                }
                onClick={() => handleRequestPublish("OFFLINE")}
              >
                <ArrowDownToLine className="mr-1.5 size-3.5" />
                下架
              </Button>
            ) : (
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={
                  formDirty ||
                  animeQuery.isFetching ||
                  animeQuery.isError ||
                  animeQuery.isPaused ||
                  publishMutation.isPending
                }
                onClick={() => handleRequestPublish("PUBLISHED")}
              >
                <ArrowUpFromLine className="mr-1.5 size-3.5" />
                上架
              </Button>
            )}
          </div>
        )}
      </div>

      {isEdit && (animeQuery.isError || animeQuery.isPaused) && (
        <Alert variant="destructive" className="items-center">
          <AlertCircle className="size-4" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>
              最新详情刷新失败，当前展示的可能不是最新内容，请重试后再保存
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={animeQuery.isFetching}
              onClick={() => void animeQuery.refetch()}
            >
              重试
            </Button>
          </AlertDescription>
        </Alert>
      )}

      {optionsError && (
        <Alert variant="destructive" className="items-center">
          <AlertCircle className="size-4" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>分类或标签选项加载失败，请重试后再保存</span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => {
                void categoriesQuery.refetch();
                void tagsQuery.refetch();
              }}
            >
              重试
            </Button>
          </AlertDescription>
        </Alert>
      )}

      <AnimeForm
        key={anime?.id ?? "new"}
        anime={anime}
        dataUpdatedAt={isEdit ? animeQuery.dataUpdatedAt : undefined}
        submitDisabled={
          isEdit && (animeQuery.isError || animeQuery.fetchStatus !== "idle")
        }
        categoryOptions={categoryOptions}
        tagOptions={tagOptions}
        onDirtyChange={setFormDirty}
        onCreated={(savedId) => {
          navigate(`/animes/${savedId}`, { replace: true });
        }}
      />

      <ConfirmDialog
        open={Boolean(pendingStatus)}
        onOpenChange={(open) => {
          if (!open) setPendingStatus(null);
        }}
        title={
          pendingStatus === "PUBLISHED"
            ? `确认上架「${anime?.title ?? ""}」？`
            : `确认下架「${anime?.title ?? ""}」？`
        }
        description={
          pendingStatus === "PUBLISHED"
            ? "上架后将在用户端番剧目录与搜索中公开可见。"
            : "下架后用户端将无法访问该番剧及关联分集，可随时重新上架。"
        }
        submitting={publishMutation.isPending}
        onConfirm={() => {
          if (pendingStatus) {
            publishMutation.mutate(pendingStatus);
          }
        }}
      />
    </div>
  );
}
