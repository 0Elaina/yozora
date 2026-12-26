import type { HttpClient, HttpRequestConfig } from "../core/http";
import type { AccountSummary, AuthTokenPayload } from "./store";

const ANON_REQUEST_CONFIG: HttpRequestConfig = {
  skipAuth: true,
  skipAuthRefresh: true,
};

export interface LoginParams {
  username: string;
  password: string;
}

export interface RegisterParams {
  username: string;
  password: string;
  nickname?: string;
}

export interface ChangePasswordParams {
  currentPassword: string;
  newPassword: string;
}

/** 创建 C 端认证接口调用集（固定使用 COOKIE 刷新令牌模式） */
export function createWebAuthApi(client: HttpClient) {
  return {
    login(params: LoginParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/login",
        { ...params, refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
    register(params: RegisterParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/register",
        {
          username: params.username,
          password: params.password,
          ...(params.nickname ? { nickname: params.nickname } : {}),
          refreshTokenMode: "COOKIE",
        },
        ANON_REQUEST_CONFIG,
      );
    },
    refresh(): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/refresh",
        { refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
    logout(): Promise<void> {
      return client.post<void>(
        "/auth/logout",
        { refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
  };
}

/** 创建管理端认证与自助改密接口调用集（固定使用 COOKIE 刷新令牌模式） */
export function createAdminAuthApi(client: HttpClient) {
  return {
    login(params: LoginParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/admin/auth/login",
        { ...params, refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
    refresh(): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/admin/auth/refresh",
        {},
        ANON_REQUEST_CONFIG,
      );
    },
    logout(): Promise<void> {
      return client.post<void>("/admin/auth/logout", {}, ANON_REQUEST_CONFIG);
    },
    getMe(): Promise<AccountSummary> {
      return client.get<AccountSummary>("/admin/auth/me");
    },
    changePassword(params: ChangePasswordParams): Promise<void> {
      return client.put<void>("/admin/auth/password", params);
    },
  };
}
