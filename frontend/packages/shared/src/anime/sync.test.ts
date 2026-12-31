import type { AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { createAdminAnimeSyncApi } from "./sync";

describe("admin anime sync api", () => {
  it("按契约发送外源搜索、放送表、预览、导入与单番映射同步请求", async () => {
    const calls: Array<{
      method?: string;
      url?: string;
      params?: unknown;
      data?: unknown;
      timeout?: number;
    }> = [];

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
          timeout: config.timeout,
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

    const api = createAdminAnimeSyncApi(http);

    await api.search({ keyword: " 葬送的芙莉莲 ", page: 2, size: 10 });
    await api.getCalendar();
    await api.preview(" 400602 ");
    await api.importAnime({
      externalId: " 400602 ",
      categoryId: "101",
      syncEpisodes: true,
      autoCreateTags: true,
      autoSyncEnabled: false,
    });
    await api.getMapping("5001");
    await api.saveMapping("5001", {
      externalId: " 400602 ",
      externalUrl: "   ",
      autoSyncEnabled: true,
    });
    await api.updateAutoSync("5001", {
      externalId: " 400602 ",
      autoSyncEnabled: false,
    });
    await api.deleteMapping("5001");
    await api.syncAnime("5001", {
      syncMode: "FILL_MISSING",
      syncEpisodes: true,
      replaceCover: true,
    });
    await api.syncAnime("5001", {
      syncMode: "OVERWRITE_METADATA",
      syncEpisodes: false,
      replaceCover: true,
    });

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/anime-sync/search",
        params: {
          source: "BANGUMI",
          keyword: "葬送的芙莉莲",
          page: 2,
          size: 10,
        },
        data: undefined,
        timeout: 30_000,
      },
      {
        method: "get",
        url: "/admin/anime-sync/calendar",
        params: { source: "BANGUMI" },
        data: undefined,
        timeout: 30_000,
      },
      {
        method: "get",
        url: "/admin/anime-sync/preview",
        params: { source: "BANGUMI", externalId: "400602" },
        data: undefined,
        timeout: 30_000,
      },
      {
        method: "post",
        url: "/admin/anime-sync/import",
        params: undefined,
        data: JSON.stringify({
          source: "BANGUMI",
          externalId: "400602",
          categoryId: "101",
          syncEpisodes: true,
          autoCreateTags: true,
          autoSyncEnabled: false,
        }),
        timeout: 60_000,
      },
      {
        method: "get",
        url: "/admin/animes/5001/external-mapping",
        params: { source: "BANGUMI" },
        data: undefined,
        timeout: 15_000,
      },
      {
        method: "put",
        url: "/admin/animes/5001/external-mapping",
        params: undefined,
        data: JSON.stringify({
          source: "BANGUMI",
          externalId: "400602",
          autoSyncEnabled: true,
        }),
        timeout: 15_000,
      },
      {
        method: "put",
        url: "/admin/animes/5001/external-mapping/auto-sync",
        params: undefined,
        data: JSON.stringify({
          source: "BANGUMI",
          externalId: "400602",
          autoSyncEnabled: false,
        }),
        timeout: 15_000,
      },
      {
        method: "delete",
        url: "/admin/animes/5001/external-mapping",
        params: { source: "BANGUMI" },
        data: undefined,
        timeout: 15_000,
      },
      {
        method: "post",
        url: "/admin/animes/5001/sync",
        params: undefined,
        data: JSON.stringify({
          source: "BANGUMI",
          syncMode: "FILL_MISSING",
          syncEpisodes: true,
          replaceCover: false,
        }),
        timeout: 60_000,
      },
      {
        method: "post",
        url: "/admin/animes/5001/sync",
        params: undefined,
        data: JSON.stringify({
          source: "BANGUMI",
          syncMode: "OVERWRITE_METADATA",
          syncEpisodes: false,
          replaceCover: true,
        }),
        timeout: 60_000,
      },
    ]);
  });
});
