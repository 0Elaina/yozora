import type { AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { createAdminCommentApi } from "./comment";
import { createAdminDanmakuApi, createWebDanmakuApi } from "./danmaku";
import { createWebFavoriteApi } from "./favorite";
import { createAdminReviewApi } from "./review";
import { createWebWatchApi } from "./watch";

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

describe("admin interaction moderation apis", () => {
  it("按契约发送弹幕分页、单条/批量状态更新与删除请求", async () => {
    const { http, calls } = createMockHttp();
    const api = createAdminDanmakuApi(http);

    await api.pageDanmakus({
      page: 2,
      size: 50,
      animeId: "101",
      episodeId: "201",
      userId: "301",
      status: "HIDDEN",
      keyword: "  高能  ",
      createdFrom: "2026-12-01T00:00:00.000Z",
      createdTo: "2026-12-31T23:59:59.999Z",
    });
    await api.updateStatus("401", "HIDDEN");
    await api.batchUpdateStatus(["401", "402"], "NORMAL");
    await api.deleteDanmaku("401");
    await api.batchDeleteDanmakus(["401", "402"]);

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/danmakus",
        params: {
          page: 2,
          size: 50,
          animeId: "101",
          episodeId: "201",
          userId: "301",
          status: "HIDDEN",
          keyword: "高能",
          createdFrom: "2026-12-01T00:00:00.000Z",
          createdTo: "2026-12-31T23:59:59.999Z",
        },
        data: undefined,
      },
      {
        method: "put",
        url: "/admin/danmakus/401/status",
        params: undefined,
        data: JSON.stringify({ status: "HIDDEN" }),
      },
      {
        method: "put",
        url: "/admin/danmakus/batch-status",
        params: undefined,
        data: JSON.stringify({
          danmakuIds: ["401", "402"],
          status: "NORMAL",
        }),
      },
      {
        method: "delete",
        url: "/admin/danmakus/401",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/danmakus/batch-delete",
        params: undefined,
        data: JSON.stringify({ danmakuIds: ["401", "402"] }),
      },
    ]);
  });

  it("按契约发送评价分页、状态更新与删除请求并保留 false 布尔筛选项", async () => {
    const { http, calls } = createMockHttp();
    const api = createAdminReviewApi(http);

    await api.pageReviews({
      page: 1,
      size: 20,
      animeId: "101",
      userId: "301",
      status: "BLOCKED",
      hasContent: false,
      keyword: "  ",
    });
    await api.updateStatus("501", "BLOCKED");
    await api.batchUpdateStatus(["501", "502"], "NORMAL");
    await api.deleteReview("501");
    await api.batchDeleteReviews(["501", "502"]);

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/reviews",
        params: {
          page: 1,
          size: 20,
          animeId: "101",
          userId: "301",
          status: "BLOCKED",
          hasContent: false,
          keyword: undefined,
          createdFrom: undefined,
          createdTo: undefined,
        },
        data: undefined,
      },
      {
        method: "put",
        url: "/admin/reviews/501/status",
        params: undefined,
        data: JSON.stringify({ status: "BLOCKED" }),
      },
      {
        method: "put",
        url: "/admin/reviews/batch-status",
        params: undefined,
        data: JSON.stringify({ reviewIds: ["501", "502"], status: "NORMAL" }),
      },
      {
        method: "delete",
        url: "/admin/reviews/501",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/reviews/batch-delete",
        params: undefined,
        data: JSON.stringify({ reviewIds: ["501", "502"] }),
      },
    ]);
  });

  it("按契约发送评论分页、主楼追查、状态更新与删除请求", async () => {
    const { http, calls } = createMockHttp();
    const api = createAdminCommentApi(http);

    await api.pageComments({
      page: 1,
      size: 20,
      animeId: "101",
      targetType: "EPISODE",
      targetId: "201",
      rootId: "601",
      userId: "301",
      status: "NORMAL",
      keyword: " 演出 ",
    });
    await api.updateStatus("602", "BLOCKED");
    await api.batchUpdateStatus(["601", "602"], "BLOCKED");
    await api.deleteComment("601");
    await api.batchDeleteComments(["601", "602"]);

    expect(calls).toEqual([
      {
        method: "get",
        url: "/admin/comments",
        params: {
          page: 1,
          size: 20,
          animeId: "101",
          targetType: "EPISODE",
          targetId: "201",
          rootId: "601",
          userId: "301",
          status: "NORMAL",
          keyword: "演出",
          createdFrom: undefined,
          createdTo: undefined,
        },
        data: undefined,
      },
      {
        method: "put",
        url: "/admin/comments/602/status",
        params: undefined,
        data: JSON.stringify({ status: "BLOCKED" }),
      },
      {
        method: "put",
        url: "/admin/comments/batch-status",
        params: undefined,
        data: JSON.stringify({
          commentIds: ["601", "602"],
          status: "BLOCKED",
        }),
      },
      {
        method: "delete",
        url: "/admin/comments/601",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/admin/comments/batch-delete",
        params: undefined,
        data: JSON.stringify({ commentIds: ["601", "602"] }),
      },
    ]);
  });
});

describe("web interaction apis", () => {
  it("按契约发送收藏、取消收藏、收藏分页与番剧互动概览请求", async () => {
    const { http, calls } = createMockHttp();
    const api = createWebFavoriteApi(http);

    await api.addFavorite("101");
    await api.removeFavorite("101");
    await api.pageFavorites({ page: 2, size: 12 });
    await api.getAnimeInteractionOverview("101");

    expect(calls).toEqual([
      {
        method: "put",
        url: "/favorites/101",
        params: undefined,
        data: undefined,
      },
      {
        method: "delete",
        url: "/favorites/101",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/favorites",
        params: { page: 2, size: 12 },
        data: undefined,
      },
      {
        method: "get",
        url: "/interactions/animes/101",
        params: undefined,
        data: undefined,
      },
    ]);
  });

  it("按契约发送进度上报、单集/番剧进度查询与观看历史管理请求", async () => {
    const { http, calls } = createMockHttp();
    const api = createWebWatchApi(http);

    await api.reportProgress("201", 845.9);
    await api.reportProgress("201", -12);
    await api.getEpisodeProgress("201");
    await api.listAnimeProgresses("101");
    await api.pageWatchHistories({ page: 1, size: 24 });
    await api.deleteWatchHistory("101");
    await api.batchDeleteWatchHistories(["101", "102"]);
    await api.clearWatchHistories();

    expect(calls).toEqual([
      {
        method: "put",
        url: "/watch-progress/201",
        params: undefined,
        data: JSON.stringify({ progressSeconds: 845 }),
      },
      {
        method: "put",
        url: "/watch-progress/201",
        params: undefined,
        data: JSON.stringify({ progressSeconds: 0 }),
      },
      {
        method: "get",
        url: "/watch-progress/episodes/201",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/watch-progress/animes/101",
        params: undefined,
        data: undefined,
      },
      {
        method: "get",
        url: "/watch-histories",
        params: { page: 1, size: 24 },
        data: undefined,
      },
      {
        method: "delete",
        url: "/watch-histories/101",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/watch-histories/batch-delete",
        params: undefined,
        data: JSON.stringify({ animeIds: ["101", "102"] }),
      },
      {
        method: "delete",
        url: "/watch-histories",
        params: undefined,
        data: undefined,
      },
    ]);
  });

  it("未观看过分集且后端省略 data 时 getEpisodeProgress 返回 null", async () => {
    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "user-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => ({
        status: 200,
        statusText: "OK",
        headers: {},
        config,
        data: { code: API_CODES.SUCCESS, message: "响应成功" },
      }),
    });
    const api = createWebWatchApi(http);

    await expect(api.getEpisodeProgress("201")).resolves.toBeNull();
  });

  it("按契约拉取、发送（规范化颜色/时间/去首尾空白）并删除本人弹幕", async () => {
    const { http, calls } = createMockHttp();
    const api = createWebDanmakuApi(http);

    await api.listEpisodeDanmakus("201");
    await api.sendDanmaku("201", {
      timeMs: 125400.6,
      mode: "TOP",
      color: "#ff66aa",
      content: "  前方高能！  ",
    });
    await api.deleteDanmaku("701");

    expect(calls).toEqual([
      {
        method: "get",
        url: "/danmakus/episodes/201",
        params: undefined,
        data: undefined,
      },
      {
        method: "post",
        url: "/danmakus/episodes/201",
        params: undefined,
        data: JSON.stringify({
          timeMs: 125401,
          mode: "TOP",
          color: "#FF66AA",
          content: "前方高能！",
        }),
      },
      {
        method: "delete",
        url: "/danmakus/701",
        params: undefined,
        data: undefined,
      },
    ]);
  });
});
