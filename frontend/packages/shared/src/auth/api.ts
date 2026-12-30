import type { HttpClient, HttpRequestConfig } from "../core/http";
import type { AccountSummary, AuthTokenPayload } from "./store";

const ANON_REQUEST_CONFIG: HttpRequestConfig = {
  skipAuth: true,
  skipAuthRefresh: true,
};

export type PublicEmailCodePurpose = "REGISTER" | "LOGIN" | "RESET_PASSWORD";

export interface SendEmailCodeParams {
  email: string;
  purpose: PublicEmailCodePurpose;
}

export interface LoginParams {
  identifier: string;
  password: string;
}

export interface EmailCodeLoginParams {
  email: string;
  code: string;
}

export interface AdminLoginParams {
  username: string;
  password: string;
}

export interface RegisterParams {
  email: string;
  code: string;
  password: string;
  nickname?: string;
}

export interface ResetPasswordParams {
  email: string;
  code: string;
  newPassword: string;
}

export interface ChangePasswordParams {
  currentPassword?: string;
  newPassword: string;
}

/** 创建 C 端认证接口调用集（固定使用 COOKIE 刷新令牌模式） */
export function createWebAuthApi(client: HttpClient) {
  return {
    sendEmailCode(params: SendEmailCodeParams): Promise<void> {
      return client.post<void>(
        "/auth/email-codes",
        params,
        ANON_REQUEST_CONFIG,
      );
    },
    login(params: LoginParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/login",
        { ...params, refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
    loginByEmailCode(params: EmailCodeLoginParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/login/email-code",
        { ...params, refreshTokenMode: "COOKIE" },
        ANON_REQUEST_CONFIG,
      );
    },
    register(params: RegisterParams): Promise<AuthTokenPayload> {
      return client.post<AuthTokenPayload>(
        "/auth/register",
        {
          email: params.email,
          code: params.code,
          password: params.password,
          ...(params.nickname ? { nickname: params.nickname } : {}),
          refreshTokenMode: "COOKIE",
        },
        ANON_REQUEST_CONFIG,
      );
    },
    resetPassword(params: ResetPasswordParams): Promise<void> {
      return client.post<void>(
        "/auth/password/reset",
        params,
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
    login(params: AdminLoginParams): Promise<AuthTokenPayload> {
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
