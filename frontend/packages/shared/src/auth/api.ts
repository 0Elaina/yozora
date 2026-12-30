import type { HttpClient, HttpRequestConfig } from "../core/http";
import type { AccountSummary, AuthTokenPayload } from "./store";

const ANON_REQUEST_CONFIG: HttpRequestConfig = {
  skipAuth: true,
  skipAuthRefresh: true,
};

export type PublicEmailCodePurpose = "REGISTER" | "LOGIN" | "RESET_PASSWORD";

export const OAUTH_PROVIDERS = ["GITHUB", "GOOGLE"] as const;
export type OAuthProvider = (typeof OAUTH_PROVIDERS)[number];
export type OAuthAction = "LOGIN" | "BIND";

export const OAUTH_PROVIDER_LABELS: Record<OAuthProvider, string> = {
  GITHUB: "GitHub",
  GOOGLE: "Google",
};

export const OAUTH_CALLBACK_ERROR_MESSAGES: Record<string, string> = {
  OAUTH_ACCESS_DENIED: "你已取消第三方授权",
  OAUTH_STATE_INVALID: "授权状态已失效或过期，请重新发起",
  OAUTH_EXCHANGE_FAILED: "第三方授权服务调用失败，请稍后重试",
  OAUTH_PROVIDER_DISABLED: "该第三方登录平台暂未启用",
};

export interface OAuthIdentity {
  provider: OAuthProvider;
  providerUsername: string | null;
  providerEmail: string | null;
  boundAt: string;
}

export interface OAuthAuthorizePayload {
  authorizeUrl: string;
}

export interface OAuthLoginPayload extends AuthTokenPayload {
  redirectPath: string;
}

export function toOAuthProviderSlug(provider: OAuthProvider): string {
  return provider.toLowerCase();
}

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
  verificationCode?: string;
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
    listOAuthProviders(): Promise<OAuthProvider[]> {
      return client.get<OAuthProvider[]>(
        "/auth/oauth/providers",
        ANON_REQUEST_CONFIG,
      );
    },
    authorizeOAuth(
      provider: OAuthProvider,
      redirect?: string,
    ): Promise<OAuthAuthorizePayload> {
      return client.post<OAuthAuthorizePayload>(
        `/auth/oauth/${toOAuthProviderSlug(provider)}/authorize`,
        redirect ? { redirect } : {},
        ANON_REQUEST_CONFIG,
      );
    },
    exchangeOAuthTicket(ticket: string): Promise<OAuthLoginPayload> {
      return client.post<OAuthLoginPayload>(
        "/auth/oauth/exchange",
        { ticket, refreshTokenMode: "COOKIE" },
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
