import { MutationCache, QueryClient } from "@tanstack/react-query";
import {
  type ApiError,
  type AuthState,
  createAuthStore,
  createHttpClient,
  createWebAuthApi,
  getErrorMessage,
  shouldRetryQuery,
} from "@yozora/shared";
import { toast } from "sonner";
import { useStore } from "zustand";

export const webQueryClient = new QueryClient({
  mutationCache: new MutationCache({
    onError(error, _variables, _context, mutation) {
      if (mutation.meta?.silentError) return;
      toast.error(getErrorMessage(error));
    },
  }),
  defaultOptions: {
    queries: {
      retry: shouldRetryQuery,
      refetchOnWindowFocus: false,
      staleTime: 30_000,
    },
  },
});

const managedAuth = createAuthStore({
  channelName: "yozora-web-auth",
  onExternalSessionSync() {
    void webQueryClient.invalidateQueries();
  },
  onExternalSignOut() {
    void webQueryClient.invalidateQueries();
  },
});

export const webAuthStore = managedAuth.store;

function handleAuthInvalidated(error: ApiError) {
  const wasAuthenticated = webAuthStore.getState().status === "authenticated";
  webAuthStore.getState().clearSession(true);
  void webQueryClient.invalidateQueries();
  if (wasAuthenticated) {
    toast.error(error.message || "登录状态已失效，请重新登录");
  }
}

export const webHttp = createHttpClient({
  getAccessToken: () => webAuthStore.getState().accessToken,
  async refreshSession() {
    const payload = await webAuthApi.refresh();
    webAuthStore.getState().setSession(payload);
    return payload.accessToken;
  },
  onAuthInvalidated: handleAuthInvalidated,
});

export const webAuthApi = createWebAuthApi(webHttp);

let bootstrapPromise: Promise<void> | null = null;

/** 冷启动静默恢复 C 端登录态（Cookie 缺失时静默降级为游客，不弹错误提示） */
export function bootstrapWebAuth(): Promise<void> {
  if (!bootstrapPromise) {
    bootstrapPromise = webAuthApi
      .refresh()
      .then((payload) => {
        webAuthStore.getState().setSession(payload, false);
      })
      .catch(() => {
        webAuthStore.getState().clearSession(false);
      });
  }
  return bootstrapPromise;
}

export function useWebAuth<T>(selector: (state: AuthState) => T): T {
  return useStore(webAuthStore, selector);
}
