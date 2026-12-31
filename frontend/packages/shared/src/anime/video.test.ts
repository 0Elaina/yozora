import type { AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import {
  createAdminEpisodeVideoApi,
  createPublicEpisodeVideoApi,
} from "./video";

describe("episode video api", () => {
  it("按契约发送管理端转码版本治理与公开播放源请求", async () => {
    const calls: Array<{
      method?: string;
      url?: string;
      params?: unknown;
      data?: unknown;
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

    const adminVideo = createAdminEpisodeVideoApi(http);
    const publicVideo = createPublicEpisodeVideoApi(http);

    await adminVideo.pageVideos({
      page: 2,
      size: 10,
      status: "FAILED",
      animeId: "1001",
    });
    await adminVideo.listEpisodeVideos("2001");
    await adminVideo.createEpisodeVideo("2001", "9001");
    await adminVideo.retryEpisodeVideo("2001", "3001");
    await adminVideo.activateEpisodeVideo("2001", "3001");
    await adminVideo.clearActiveEpisodeVideo("2001");
    await adminVideo.deleteEpisodeVideo("2001", "3001");
    await publicVideo.getPlaySource("2001");

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/episodes/videos",
        params: { page: 2, size: 10, status: "FAILED", animeId: "1001" },
        data: undefined,
      },
      {
        method: "get",
        url: "/admin/episodes/2001/videos",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/episodes/2001/videos",
        params: undefined,
        data: JSON.stringify({ sourceFileId: "9001" }),
      },
      {
        method: "post",
        url: "/admin/episodes/2001/videos/3001/retry",
        params: undefined,
        data: undefined,
      },
      {
        method: "put",
        url: "/admin/episodes/2001/videos/3001/activate",
        params: undefined,
        data: undefined,
      },
      {
        method: "delete",
        url: "/admin/episodes/2001/active-video",
        params: undefined,
        data: undefined,
      },
      {
        method: "delete",
        url: "/admin/episodes/2001/videos/3001",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/episodes/2001/play",
        params: undefined,
        data: undefined,
      },
    ]);
  });
});
