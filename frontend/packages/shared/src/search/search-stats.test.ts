import type { AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { createAdminStatsApi } from "../stats/admin";
import { createAdminRankingApi, createWebRankingApi } from "./ranking";
import {
  createAdminSearchApi,
  createWebSearchApi,
  parseHighlightSegments,
} from "./search";

interface RecordedCall {
  method?: string;
  url?: string;
  params?: unknown;
  data?: unknown;
}

function createMockHttp() {
  const calls: RecordedCall[] = [];
  const http = createHttpClient({
    getSessionSnapshot: () => ({
      accessToken: "admin-token",
      accountId: "1",
      epoch: 1,
    }),
    refreshSession: vi.fn(async () => null),
    onAuthInvalidated: vi.fn(),
    adapter: async (config) => {
      calls.push({
        method: config.method,
        url: config.url,
        params: config.params,
        data: config.data,
      });
      return {
        status: 200,
        statusText: "OK",
        headers: {},
        config,
        data: { code: API_CODES.SUCCESS, message: "响应成功", data: {} },
      } satisfies AxiosResponse;
    },
  });
  return { http, calls };
}

describe("search, ranking, and admin stats apis", () => {
  it("按契约发送搜索索引运维与排行榜缓存刷新及查询请求", async () => {
    const { http, calls } = createMockHttp();
    const searchApi = createAdminSearchApi(http);
    const adminRankingApi = createAdminRankingApi(http);
    const webRankingApi = createWebRankingApi(http);

    await searchApi.getIndexStatus();
    await searchApi.triggerReindex();
    await searchApi.syncAnimes(["1001", "1002"]);
    await adminRankingApi.evictRankingCache();
    await webRankingApi.getAnimeRanking({
      type: "SCORE",
      categoryId: "501",
      limit: 20,
    });

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/search/animes/status",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/search/animes/reindex",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/search/animes/sync",
        params: undefined,
        data: JSON.stringify({ animeIds: ["1001", "1002"] }),
      },
      {
        method: "delete",
        url: "/admin/rankings/animes/cache",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/rankings/animes",
        params: { type: "SCORE", categoryId: "501", limit: 20 },
        data: undefined,
      },
    ]);
  });

  it("按契约发送四领域管理端只读统计请求", async () => {
    const { http, calls } = createMockHttp();
    const statsApi = createAdminStatsApi(http);

    await statsApi.getUserStats(14);
    await statsApi.getAnimeStats();
    await statsApi.getFileStats();
    await statsApi.getInteractionStats(30);

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/users/stats",
        params: { days: 14 },
        data: undefined,
      },
      {
        method: "get",
        url: "/admin/animes/stats",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/admin/files/stats",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/admin/interactions/stats",
        params: { days: 30 },
        data: undefined,
      },
    ]);
  });

  it("按契约发送 C 端全文搜索与标题联想请求并安全解析高亮片段", async () => {
    const { http, calls } = createMockHttp();
    const webSearchApi = createWebSearchApi(http);

    await webSearchApi.searchAnimes({
      page: 2,
      size: 24,
      keyword: " 芙莉莲 ",
      categoryId: "101",
      tagIds: ["201", "202"],
      year: 2023,
      season: "AUTUMN",
      region: "JAPAN",
      broadcastStatus: "FINISHED",
      sort: "SCORE",
    });
    await webSearchApi.suggestAnimes(" 葬送 ", 6);

    expect(calls).toEqual([
      {
        method: "get",
        url: "/search/animes",
        params: {
          page: 2,
          size: 24,
          keyword: "芙莉莲",
          categoryId: "101",
          tagIds: ["201", "202"],
          year: 2023,
          season: "AUTUMN",
          region: "JAPAN",
          broadcastStatus: "FINISHED",
          sort: "SCORE",
        },
        data: undefined,
      },
      {
        method: "get",
        url: "/search/animes/suggestions",
        params: { keyword: "葬送", limit: 6 },
        data: undefined,
      },
    ]);

    expect(
      parseHighlightSegments(
        "葬送的<mark>芙莉莲</mark> &amp; &lt;script&gt;<mark>番外</mark>",
      ),
    ).toEqual([
      { text: "葬送的", highlighted: false },
      { text: "芙莉莲", highlighted: true },
      { text: " & <script>", highlighted: false },
      { text: "番外", highlighted: true },
    ]);
  });
});
