import { createStore, type StoreApi } from "zustand/vanilla";
import type { HttpClient, HttpRequestConfig } from "./http";
import type { AccountSummary, AuthTokenPayload } from "./types";

export type AuthStatus = "hydrating" | "authenticated" | "unauthenticated";

export interface AuthState {
  status: AuthStatus;
  accessToken: string | null;
  account: AccountSummary | null;
  setSession: (
    payload: Pick<AuthTokenPayload, "accessToken" | "account">,
    broadcast?: boolean,
  ) => void;
  setAccount: (account: AccountSummary) => void;
  clearSession: (broadcast?: boolean) => void;
}

type AuthBroadcastMessage =
  | {
      type: "SESSION_SYNC";
      accessToken: string;
      account: AccountSummary;
    }
  | {
      type: "SIGNED_OUT";
    };

export interface AuthStoreOptions {
  channelName: string;
  onExternalSessionSync?: () => void;
  onExternalSignOut?: () => void;
}

export interface ManagedAuthStore {
  store: StoreApi<AuthState>;
  destroy: () => void;
}

/** 创建纯内存 Access Token 认证存储，并通过同源 BroadcastChannel 同步同端多标签态 */
export function createAuthStore(options: AuthStoreOptions): ManagedAuthStore {
  const channel =
    typeof BroadcastChannel !== "undefined"
      ? new BroadcastChannel(options.channelName)
      : null;

  const postMessage = (message: AuthBroadcastMessage) => {
    try {
      channel?.postMessage(message);
    } catch {
      // 忽略已关闭频道的广播异常
    }
  };

  const store = createStore<AuthState>((set) => ({
    status: "hydrating",
    accessToken: null,
    account: null,
    setSession(payload, broadcast = true) {
      set({
        status: "authenticated",
        accessToken: payload.accessToken,
        account: payload.account,
      });
      if (broadcast) {
        postMessage({
          type: "SESSION_SYNC",
          accessToken: payload.accessToken,
          account: payload.account,
        });
      }
    },
    setAccount(account) {
      set((state) => (state.accessToken ? { account } : state));
    },
    clearSession(broadcast = true) {
      set({
        status: "unauthenticated",
        accessToken: null,
        account: null,
      });
      if (broadcast) {
        postMessage({ type: "SIGNED_OUT" });
      }
    },
  }));

  if (channel) {
    channel.onmessage = (event: MessageEvent<AuthBroadcastMessage>) => {
      const data = event.data;
      if (!data || typeof data !== "object") return;

      if (data.type === "SESSION_SYNC") {
        store.getState().setSession(
          {
            accessToken: data.accessToken,
            account: data.account,
          },
          false,
        );
        options.onExternalSessionSync?.();
      } else if (data.type === "SIGNED_OUT") {
        store.getState().clearSession(false);
        options.onExternalSignOut?.();
      }
    };
  }

  return {
    store,
    destroy() {
      channel?.close();
    },
  };
}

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
