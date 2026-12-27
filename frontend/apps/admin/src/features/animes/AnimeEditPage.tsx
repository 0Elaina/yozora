import { useQuery } from "@tanstack/react-query";
import { Alert, AlertDescription } from "@yozora/ui/components/alert";
import { Button } from "@yozora/ui/components/button";
import { AlertCircle, ArrowLeft } from "lucide-react";
import { useEffect, useMemo } from "react";
import { Link, useNavigate, useOutletContext } from "react-router";
import { publicCategoryApi, publicTagApi } from "@/lib/client";
import type { AnimeWorkspaceContext } from "./AnimeWorkspaceLayout";
import { AnimeForm, type CategorySelectOption } from "./components/AnimeForm";
import type { TagSelectOption } from "./components/TagMultiSelect";

/** 番剧新建页（独立路由）与工作区基础资料 Tab（嵌套子路由）共用视图 */
export function AnimeEditPage() {
  const navigate = useNavigate();
  const workspace = useOutletContext<AnimeWorkspaceContext | undefined>();
  const anime = workspace?.anime ?? null;
  const isEdit = Boolean(workspace);
  const setFormDirty = workspace?.setFormDirty;

  useEffect(() => {
    return () => {
      setFormDirty?.(false);
    };
  }, [setFormDirty]);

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
    const current = anime?.category;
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
  }, [categoriesQuery.data, categoriesQuery.isSuccess, anime]);

  const tagOptions = useMemo<TagSelectOption[]>(() => {
    const enabledList = (tagsQuery.data ?? []).map((item) => ({
      id: item.id,
      name: item.name,
      featured: item.featured,
    }));
    const enabledSet = new Set(enabledList.map((item) => item.id));
    const disabledBound = (anime?.tags ?? [])
      .filter((tag) => !enabledSet.has(tag.id))
      .map((tag) => ({
        id: tag.id,
        name: tag.name,
        disabled: tagsQuery.isSuccess,
      }));
    return [...enabledList, ...disabledBound];
  }, [tagsQuery.data, tagsQuery.isSuccess, anime]);

  const optionsError = categoriesQuery.isError || tagsQuery.isError;

  return (
    <div className="space-y-5">
      {!isEdit && (
        <div className="flex flex-wrap items-center gap-3">
          <Button variant="ghost" size="sm" asChild className="-ml-2">
            <Link to="/animes">
              <ArrowLeft className="mr-1 size-4" />
              返回
            </Link>
          </Button>
          <h1 className="font-display text-2xl font-semibold tracking-tight">
            新增番剧
          </h1>
        </div>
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
        dataUpdatedAt={workspace?.animeQuery.dataUpdatedAt}
        submitDisabled={Boolean(
          workspace &&
            (workspace.animeQuery.isError ||
              workspace.animeQuery.fetchStatus !== "idle"),
        )}
        categoryOptions={categoryOptions}
        tagOptions={tagOptions}
        onDirtyChange={setFormDirty}
        onCreated={(savedId) => {
          navigate(`/animes/${savedId}`, { replace: true });
        }}
      />
    </div>
  );
}
