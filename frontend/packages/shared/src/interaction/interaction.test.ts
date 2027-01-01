import type { AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { createAdminCommentApi } from "./comment";
import { createAdminDanmakuApi } from "./danmaku";
import { createAdminReviewApi } from "./review";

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
