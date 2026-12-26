import { createStore, type StoreApi } from "zustand/vanilla";
import type { HttpClient, HttpRequestConfig } from "./http";
import type { AccountSummary, AuthTokenPayload } from "./types";

export type AuthStatus = "hydrating" | "authenticated" | "unauthenticated";

export interface AuthState {
  status: AuthStatus;
  /** 会话纪元：登录、退出或切换账号时递增，同账号令牌轮转保持不变 */
  sessionEpoch: number;
  accessToken: string | null;
  account: AccountSummary | null;
  setSession: (
    payload: Pick<AuthTokenPayload, "accessToken" | "account">,
    broadcast?: boolean,
  ) => void;
  setAccount: (account: AccountSummary, broadcast?: boolean) => void;
  clearSession: (broadcast?: boolean) => void;
}

type AuthBroadcastMessage =
  | {
      type: "SESSION_SYNC";
      accessToken: string;
      account: AccountSummary;
    }
  | {
      type: "ACCOUNT_SYNC";
      account: AccountSummary;
    }
  | {
      type: "SIGNED_OUT";
    };

export interface AuthStoreOptions {
  channelName: string;
  onExternalSessionSync?: (accountChanged: boolean) => void;
  onExternalAccountSync?: () => void;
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
    sessionEpoch: 0,
    accessToken: null,
    account: null,
    setSession(payload, broadcast = true) {
      set((state) => {
        const isSameActiveAccount =
          state.status === "authenticated" &&
          state.account?.id === payload.account.id;
        return {
          status: "authenticated",
          sessionEpoch: isSameActiveAccount
            ? state.sessionEpoch
            : state.sessionEpoch + 1,
          accessToken: payload.accessToken,
          account: payload.account,
        };
      });
      if (broadcast) {
        postMessage({
          type: "SESSION_SYNC",
          accessToken: payload.accessToken,
          account: payload.account,
        });
      }
    },
    setAccount(account, broadcast = true) {
      let updated = false;
      set((state) => {
        if (!state.accessToken || state.account?.id !== account.id) {
          return state;
        }
        updated = true;
        return { account };
      });
      if (updated && broadcast) {
        postMessage({ type: "ACCOUNT_SYNC", account });
      }
    },
    clearSession(broadcast = true) {
      set((state) => ({
        status: "unauthenticated",
        sessionEpoch: state.sessionEpoch + 1,
        accessToken: null,
        account: null,
      }));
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
        const prevAccountId = store.getState().account?.id ?? null;
        store.getState().setSession(
          {
            accessToken: data.accessToken,
            account: data.account,
          },
          false,
        );
        options.onExternalSessionSync?.(prevAccountId !== data.account.id);
      } else if (data.type === "ACCOUNT_SYNC") {
        const current = store.getState();
        if (current.accessToken && current.account?.id === data.account.id) {
          current.setAccount(data.account, false);
          options.onExternalAccountSync?.();
        }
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
