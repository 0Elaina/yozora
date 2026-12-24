import { AxiosError, AxiosHeaders, type AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import {
  type AccountSummary,
  API_CODES,
  ApiError,
  createAdminAuthApi,
  createAuthStore,
  createHttpClient,
} from "./index";

const mockAccount: AccountSummary = {
  id: "1928374655123456001",
  accountType: "USER",
  username: "yozora_fan",
  nickname: "夜空旅人",
  avatarUrl: null,
  role: "USER",
};

function makeAxiosError(
  config: NonNullable<AxiosError["config"]>,
  status: number,
  code: string,
  message: string,
): AxiosError {
  const err = new AxiosError(message, "ERR_BAD_RESPONSE", config);
  err.response = {
    status,
    statusText: String(status),
    headers: { "x-request-id": "req-test" },
    config,
    data: { code, message },
  };
  return err;
}

describe("createHttpClient", () => {
  it("并发 401 合并为单次刷新并携新令牌重放全部请求", async () => {
    let token: string | null = "expired-token";
    const refreshSession = vi.fn(async () => {
      await new Promise((resolve) => setTimeout(resolve, 10));
      token = "fresh-token";
      return token;
    });
    const onAuthInvalidated = vi.fn();

    const client = createHttpClient({
      getAccessToken: () => token,
      refreshSession,
      onAuthInvalidated,
      adapter: async (config) => {
        const auth = config.headers.get("Authorization");
        if (auth !== "Bearer fresh-token") {
          throw makeAxiosError(
            config,
            401,
            API_CODES.UNAUTHORIZED,
            "登录已过期",
          );
        }
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: {
            code: API_CODES.SUCCESS,
            message: "响应成功",
            data: { url: config.url },
          },
        } satisfies AxiosResponse;
      },
    });

    const results = await Promise.all([
      client.get<{ url: string }>("/animes/1"),
      client.get<{ url: string }>("/animes/2"),
      client.get<{ url: string }>("/animes/3"),
    ]);

    expect(refreshSession).toHaveBeenCalledTimes(1);
    expect(onAuthInvalidated).not.toHaveBeenCalled();
    expect(results.map((r) => r.url)).toEqual([
      "/animes/1",
      "/animes/2",
      "/animes/3",
    ]);
  });

  it("登录端点设置 skipAuthRefresh 后遇 401 不触发续期", async () => {
    const refreshSession = vi.fn(async () => "should-not-run");
    const onAuthInvalidated = vi.fn();

    const client = createHttpClient({
      getAccessToken: () => null,
      refreshSession,
      onAuthInvalidated,
      adapter: async (config) => {
        throw makeAxiosError(
          config,
          401,
          API_CODES.INVALID_CREDENTIALS,
          "用户名或密码错误",
        );
      },
    });

    await expect(
      client.post(
        "/auth/login",
        { username: "a", password: "b" },
        { skipAuth: true, skipAuthRefresh: true },
      ),
    ).rejects.toMatchObject({
      code: API_CODES.INVALID_CREDENTIALS,
      httpStatus: 401,
    });
    expect(refreshSession).not.toHaveBeenCalled();
    expect(onAuthInvalidated).not.toHaveBeenCalled();
  });

  it("收到 403 ACCOUNT_BANNED 立即触发会话失效回调", async () => {
    const onAuthInvalidated = vi.fn();
    const client = createHttpClient({
      getAccessToken: () => "valid-token",
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated,
      adapter: async (config) => {
        throw makeAxiosError(
          config,
          403,
          API_CODES.ACCOUNT_BANNED,
          "账号已被封禁",
        );
      },
    });

    await expect(client.get("/users/me")).rejects.toBeInstanceOf(ApiError);
    expect(onAuthInvalidated).toHaveBeenCalledTimes(1);
    expect(onAuthInvalidated.mock.calls[0]?.[0]?.code).toBe(
      API_CODES.ACCOUNT_BANNED,
    );
  });

  it("刷新令牌返回 401 时触发下线，而网络抖动不误踢会话", async () => {
    const onInvalidatedAuth = vi.fn();
    const authFailClient = createHttpClient({
      getAccessToken: () => "expired",
      refreshSession: async () => {
        throw new ApiError({
          code: API_CODES.REFRESH_TOKEN_INVALID,
          message: "刷新令牌无效",
          httpStatus: 401,
        });
      },
      onAuthInvalidated: onInvalidatedAuth,
      adapter: async (config) => {
        throw makeAxiosError(config, 401, API_CODES.UNAUTHORIZED, "登录已过期");
      },
    });

    await expect(authFailClient.get("/users/me")).rejects.toMatchObject({
      code: API_CODES.REFRESH_TOKEN_INVALID,
    });
    expect(onInvalidatedAuth).toHaveBeenCalledTimes(1);

    const onInvalidatedNet = vi.fn();
    const netFailClient = createHttpClient({
      getAccessToken: () => "expired",
      refreshSession: async () => {
        throw new ApiError({
          code: "NETWORK_ERROR",
          message: "网络异常",
          httpStatus: 0,
        });
      },
      onAuthInvalidated: onInvalidatedNet,
      adapter: async (config) => {
        throw makeAxiosError(config, 401, API_CODES.UNAUTHORIZED, "登录已过期");
      },
    });

    await expect(netFailClient.get("/users/me")).rejects.toMatchObject({
      code: "NETWORK_ERROR",
    });
    expect(onInvalidatedNet).not.toHaveBeenCalled();
  });

  it("管理端 /refresh 与 /logout 发送空 JSON 对象以满足 Content-Type 校验", async () => {
    const captured: Array<{
      url?: string;
      contentType: unknown;
      data: unknown;
    }> = [];

    const client = createHttpClient({
      getAccessToken: () => null,
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        captured.push({
          url: config.url,
          contentType: new AxiosHeaders(config.headers).getContentType(),
          data: config.data,
        });
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: {
            code: API_CODES.SUCCESS,
            message: "响应成功",
            data: undefined,
          },
        } satisfies AxiosResponse;
      },
    });

    const adminAuth = createAdminAuthApi(client);
    await adminAuth.refresh();
    await adminAuth.logout();

    expect(captured).toHaveLength(2);
    for (const item of captured) {
      expect(String(item.contentType)).toContain("application/json");
      expect(item.data).toBe("{}");
    }
  });
});

describe("createAuthStore", () => {
  it("通过同源 BroadcastChannel 同步登录与退出态", async () => {
    const channelName = `yozora-test-auth-${Date.now()}`;
    const onExternalSync = vi.fn();
    const onExternalSignOut = vi.fn();

    const tabA = createAuthStore({ channelName });
    const tabB = createAuthStore({
      channelName,
      onExternalSessionSync: onExternalSync,
      onExternalSignOut,
    });

    tabA.store
      .getState()
      .setSession({ accessToken: "tok-1", account: mockAccount });
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(tabB.store.getState().status).toBe("authenticated");
    expect(tabB.store.getState().accessToken).toBe("tok-1");
    expect(onExternalSync).toHaveBeenCalledTimes(1);

    tabA.store.getState().clearSession();
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(tabB.store.getState().status).toBe("unauthenticated");
    expect(tabB.store.getState().accessToken).toBeNull();
    expect(onExternalSignOut).toHaveBeenCalledTimes(1);

    tabA.destroy();
    tabB.destroy();
  });
});
