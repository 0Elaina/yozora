import { MutationCache, QueryClient } from "@tanstack/react-query";
import {
  type ApiError,
  type AuthState,
  createAuthStore,
  createFileUploadApi,
  createHttpClient,
  createPublicEpisodeVideoApi,
  createWebAnimeApi,
  createWebAuthApi,
  createWebCategoryApi,
  createWebDanmakuApi,
  createWebEpisodeApi,
  createWebFavoriteApi,
  createWebRankingApi,
  createWebSearchApi,
  createWebTagApi,
  createWebUserApi,
  createWebWatchApi,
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
  onExternalSessionSync(accountChanged) {
    if (accountChanged) {
      webQueryClient.clear();
    } else {
      void webQueryClient.invalidateQueries();
    }
  },
  onExternalAccountSync() {
    void webQueryClient.invalidateQueries({ queryKey: ["web", "user"] });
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
  getSessionSnapshot() {
    const state = webAuthStore.getState();
    return {
      accessToken: state.accessToken,
      accountId: state.account?.id ?? null,
      epoch: state.sessionEpoch,
    };
  },
  async refreshSession(expectedEpoch) {
    const payload = await webAuthApi.refresh();
    const current = webAuthStore.getState();
    if (current.sessionEpoch !== expectedEpoch) {
      return null;
    }
    const accountChanged =
      current.account !== null && current.account.id !== payload.account.id;
    current.setSession(payload);
    if (accountChanged) {
      webQueryClient.clear();
    }
    return {
      accessToken: payload.accessToken,
      accountId: payload.account.id,
    };
  },
  onAuthInvalidated: handleAuthInvalidated,
});

export const webAuthApi = createWebAuthApi(webHttp);
export const webFileApi = createFileUploadApi(webHttp, "/files");
export const webUserApi = createWebUserApi(webHttp);
export const webCategoryApi = createWebCategoryApi(webHttp);
export const webTagApi = createWebTagApi(webHttp);
export const webAnimeApi = createWebAnimeApi(webHttp);
export const webEpisodeApi = createWebEpisodeApi(webHttp);
export const webEpisodeVideoApi = createPublicEpisodeVideoApi(webHttp);
export const webFavoriteApi = createWebFavoriteApi(webHttp);
export const webWatchApi = createWebWatchApi(webHttp);
export const webDanmakuApi = createWebDanmakuApi(webHttp);
export const webRankingApi = createWebRankingApi(webHttp);
export const webSearchApi = createWebSearchApi(webHttp);

let bootstrapPromise: Promise<void> | null = null;

/** 冷启动静默恢复 C 端登录态（校验会话纪元，避免迟到结果覆盖新登录态） */
export function bootstrapWebAuth(): Promise<void> {
  if (!bootstrapPromise) {
    const startEpoch = webAuthStore.getState().sessionEpoch;
    bootstrapPromise = webAuthApi
      .refresh()
      .then((payload) => {
        if (webAuthStore.getState().sessionEpoch === startEpoch) {
          webAuthStore.getState().setSession(payload, false);
        }
      })
      .catch(() => {
        if (webAuthStore.getState().sessionEpoch === startEpoch) {
          webAuthStore.getState().clearSession(false);
        }
      });
  }
  return bootstrapPromise;
}

export function useWebAuth<T>(selector: (state: AuthState) => T): T {
  return useStore(webAuthStore, selector);
}
