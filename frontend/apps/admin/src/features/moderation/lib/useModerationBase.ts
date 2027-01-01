import type { RowSelectionState } from "@tanstack/react-table";
import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router";
import {
  buildUtcDateRange,
  parseIsoDateParam,
  parsePageSize,
  parsePositiveId,
  parsePositiveInt,
  patchSearchParams,
} from "../lib/moderation-utils";

/** 社区治理三页共有的 URL 分页/基础筛选参数与行多选状态管理 */
export function useModerationBase() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [rowSelection, setRowSelection] = useState<RowSelectionState>({});

  const page = parsePositiveInt(searchParams.get("page"), 1);
  const size = parsePageSize(searchParams.get("size"));
  const animeId = parsePositiveId(searchParams.get("animeId"));
  const userId = parsePositiveId(searchParams.get("userId"));
  const keyword = searchParams.get("keyword")?.trim() ?? "";
  const dateFrom = parseIsoDateParam(searchParams.get("dateFrom"));
  const dateTo = parseIsoDateParam(searchParams.get("dateTo"));

  const queryKey = searchParams.toString();
  useEffect(() => {
    void queryKey;
    setRowSelection({});
  }, [queryKey]);

  const updateQuery = useCallback(
    (patch: Record<string, string | number | boolean | null | undefined>) => {
      setSearchParams(patchSearchParams(searchParams, patch));
    },
    [searchParams, setSearchParams],
  );

  const { createdFrom, createdTo } = useMemo(
    () => buildUtcDateRange(dateFrom, dateTo),
    [dateFrom, dateTo],
  );

  return {
    searchParams,
    page,
    size,
    animeId,
    userId,
    keyword,
    dateFrom,
    dateTo,
    createdFrom,
    createdTo,
    rowSelection,
    setRowSelection,
    updateQuery,
  };
}
