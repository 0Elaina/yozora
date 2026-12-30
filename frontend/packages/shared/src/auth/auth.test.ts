import { AxiosError, AxiosHeaders, type AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import {
  type AccountSummary,
  API_CODES,
  ApiError,
  changePasswordFormSchema,
  createAdminAuthApi,
  createAuthStore,
  createHttpClient,
  createWebAuthApi,
  createWebUserApi,
  emailCodeLoginFormSchema,
  registerFormSchema,
  resetPasswordFormSchema,
  setInitialPasswordFormSchema,
  updateEmailFormSchema,
  updateEmailWithPasswordFormSchema,
} from "../index";

const accountA: AccountSummary = {
  id: "1928374655123456001",
  accountType: "USER",
  username: "yozora_fan",
  email: "fan@yozora.dev",
  nickname: "夜空旅人",
  avatarUrl: null,
  role: "USER",
  hasPassword: true,
};

const accountB: AccountSummary = {
  id: "1928374655123456002",
  accountType: "USER",
  username: "yozora_b",
  email: "b@yozora.dev",
  nickname: "另一账号",
  avatarUrl: null,
  role: "USER",
  hasPassword: true,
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
      return { accessToken: token, accountId: accountA.id };
    });
    const onAuthInvalidated = vi.fn();

    const client = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: token,
        accountId: accountA.id,
        epoch: 1,
      }),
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

  it("切号后旧账号 401 不使用新账号令牌重放，旧账号 403 也不误踢新会话", async () => {
    let snapshot = {
      accessToken: "token-a" as string | null,
      accountId: accountA.id as string | null,
      epoch: 1,
    };
    const replaySpy = vi.fn();
    const onAuthInvalidated = vi.fn();

    const client = createHttpClient({
      getSessionSnapshot: () => snapshot,
      refreshSession: async () => {
        // 模拟刷新返回了已切换的账号 B 令牌
        snapshot = {
          accessToken: "token-b",
          accountId: accountB.id,
          epoch: 2,
        };
        return { accessToken: "token-b", accountId: accountB.id };
      },
      onAuthInvalidated,
      adapter: async (config) => {
        const auth = config.headers.get("Authorization");
        if (auth === "Bearer token-b") {
          replaySpy();
        }
        if (config.url === "/stale-403") {
          // 请求发出后立即切换到账号 B
          snapshot = {
            accessToken: "token-b",
            accountId: accountB.id,
            epoch: 2,
          };
          throw makeAxiosError(
            config,
            403,
            API_CODES.ACCOUNT_BANNED,
            "账号已被封禁",
          );
        }
        throw makeAxiosError(config, 401, API_CODES.UNAUTHORIZED, "登录已过期");
      },
    });

    await expect(client.put("/admin/auth/password", {})).rejects.toMatchObject({
      httpStatus: 401,
    });
    expect(replaySpy).not.toHaveBeenCalled();
    expect(onAuthInvalidated).not.toHaveBeenCalled();

    // 重置为账号 A 发出请求并在途切换为 B，返回 403 不应踢掉 B
    snapshot = { accessToken: "token-a", accountId: accountA.id, epoch: 1 };
    await expect(client.get("/stale-403")).rejects.toMatchObject({
      code: API_CODES.ACCOUNT_BANNED,
    });
    expect(onAuthInvalidated).not.toHaveBeenCalled();
  });

  it("登录端点设置 skipAuthRefresh 后遇 401 不触发续期", async () => {
    const refreshSession = vi.fn(async () => ({
      accessToken: "should-not-run",
      accountId: accountA.id,
    }));
    const onAuthInvalidated = vi.fn();

    const client = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: null,
        accountId: null,
        epoch: 0,
      }),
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

  it("当前会话收到 403 ACCOUNT_BANNED 立即触发会话失效回调", async () => {
    const onAuthInvalidated = vi.fn();
    const client = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "valid-token",
        accountId: accountA.id,
        epoch: 1,
      }),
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
      getSessionSnapshot: () => ({
        accessToken: "expired",
        accountId: accountA.id,
        epoch: 1,
      }),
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
      getSessionSnapshot: () => ({
        accessToken: "expired",
        accountId: accountA.id,
        epoch: 1,
      }),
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
      getSessionSnapshot: () => ({
        accessToken: null,
        accountId: null,
        epoch: 0,
      }),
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
  it("通过同源 BroadcastChannel 同步登录与退出态，并校验 setAccount 归属与会话纪元", async () => {
    const channelName = `yozora-test-auth-${Date.now()}`;
    const onExternalSync = vi.fn();
    const onExternalAccountSync = vi.fn();
    const onExternalSignOut = vi.fn();

    const tabA = createAuthStore({ channelName });
    const tabB = createAuthStore({
      channelName,
      onExternalSessionSync: onExternalSync,
      onExternalAccountSync,
      onExternalSignOut,
    });

    tabA.store
      .getState()
      .setSession({ accessToken: "tok-1", account: accountA });
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(tabB.store.getState().status).toBe("authenticated");
    expect(tabB.store.getState().accessToken).toBe("tok-1");
    expect(tabB.store.getState().sessionEpoch).toBe(1);
    expect(onExternalSync).toHaveBeenCalledWith(true);

    // 同账号刷新不递增 sessionEpoch
    tabB.store
      .getState()
      .setSession({ accessToken: "tok-2", account: accountA }, false);
    expect(tabB.store.getState().sessionEpoch).toBe(1);

    // 同账号修改资料广播同步至另一标签页且不递增 sessionEpoch
    tabA.store.getState().setAccount({
      ...accountA,
      nickname: "新昵称",
      avatarUrl: "http://localhost:9000/yozora-public/new.webp",
    });
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(tabB.store.getState().account?.nickname).toBe("新昵称");
    expect(tabB.store.getState().account?.avatarUrl).toBe(
      "http://localhost:9000/yozora-public/new.webp",
    );
    expect(tabB.store.getState().sessionEpoch).toBe(1);
    expect(onExternalAccountSync).toHaveBeenCalledTimes(1);

    // 跨账号 setAccount 被忽略，不会污染当前会话资料
    tabB.store.getState().setAccount(accountB);
    expect(tabB.store.getState().account?.id).toBe(accountA.id);

    tabA.store.getState().clearSession();
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(tabB.store.getState().status).toBe("unauthenticated");
    expect(tabB.store.getState().accessToken).toBeNull();
    expect(tabB.store.getState().sessionEpoch).toBe(2);
    expect(onExternalSignOut).toHaveBeenCalledTimes(1);

    tabA.destroy();
    tabB.destroy();
  });
});

describe("auth schemas", () => {
  it("校验邮箱注册表单的邮箱、验证码、密码字符集与确认密码一致性", () => {
    const valid = registerFormSchema.safeParse({
      email: "fan@yozora.dev",
      code: "123456",
      nickname: "夜空旅人",
      password: "Password!23",
      confirmPassword: "Password!23",
    });
    expect(valid.success).toBe(true);

    const invalid = registerFormSchema.safeParse({
      email: "not-an-email",
      code: "12ab",
      password: "pass word123",
      confirmPassword: "mismatch",
    });
    expect(invalid.success).toBe(false);
  });

  it("校验邮箱验证码登录、重置密码、换绑邮箱与首次设密表单", () => {
    expect(
      emailCodeLoginFormSchema.safeParse({
        email: "fan@yozora.dev",
        code: "654321",
      }).success,
    ).toBe(true);
    expect(
      resetPasswordFormSchema.safeParse({
        email: "fan@yozora.dev",
        code: "654321",
        newPassword: "NewPassword!1",
        confirmPassword: "NewPassword!1",
      }).success,
    ).toBe(true);
    expect(
      updateEmailFormSchema.safeParse({
        email: "new@yozora.dev",
        code: "000111",
      }).success,
    ).toBe(true);
    expect(
      updateEmailWithPasswordFormSchema.safeParse({
        currentPassword: "OldPassword!1",
        email: "new@yozora.dev",
        code: "000111",
      }).success,
    ).toBe(true);
    expect(
      updateEmailWithPasswordFormSchema.safeParse({
        currentPassword: "",
        email: "new@yozora.dev",
        code: "000111",
      }).success,
    ).toBe(false);
    expect(
      setInitialPasswordFormSchema.safeParse({
        verificationCode: "123456",
        newPassword: "InitPassword!1",
        confirmPassword: "InitPassword!1",
      }).success,
    ).toBe(true);
    expect(
      setInitialPasswordFormSchema.safeParse({
        verificationCode: "",
        newPassword: "InitPassword!1",
        confirmPassword: "InitPassword!1",
      }).success,
    ).toBe(false);
  });

  it("拒绝新密码与当前密码相同", () => {
    const same = changePasswordFormSchema.safeParse({
      currentPassword: "Password!23",
      newPassword: "Password!23",
      confirmPassword: "Password!23",
    });
    expect(same.success).toBe(false);
  });

  it("OAuth 授权与换票接口按小写平台路径和 COOKIE 模式发送", async () => {
    const calls: Array<{ method?: string; url?: string; data?: unknown }> = [];
    const client = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: null,
        accountId: null,
        epoch: 0,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        calls.push({
          method: config.method,
          url: config.url,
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

    const webAuth = createWebAuthApi(client);
    const webUser = createWebUserApi(client);
    await webAuth.authorizeOAuth("GITHUB", "/me/profile");
    await webAuth.exchangeOAuthTicket("ticket-123");
    await webUser.sendSecurityVerificationCode();
    await webUser.authorizeBindOAuth("GOOGLE", {
      currentPassword: "CurrentPass!1",
    });
    await webUser.unbindOAuth("GITHUB", { verificationCode: "123456" });

    expect(calls).toEqual([
      {
        method: "post",
        url: "/auth/oauth/github/authorize",
        data: JSON.stringify({ redirect: "/me/profile" }),
      },
      {
        method: "post",
        url: "/auth/oauth/exchange",
        data: JSON.stringify({
          ticket: "ticket-123",
          refreshTokenMode: "COOKIE",
        }),
      },
      {
        method: "post",
        url: "/users/me/security/code",
        data: JSON.stringify({}),
      },
      {
        method: "post",
        url: "/users/me/oauth/google/authorize",
        data: JSON.stringify({ currentPassword: "CurrentPass!1" }),
      },
      {
        method: "post",
        url: "/users/me/oauth/github/unbind",
        data: JSON.stringify({ verificationCode: "123456" }),
      },
    ]);
  });
});
