import { MutationCache, QueryClient } from "@tanstack/react-query";
import {
  type ApiError,
  type AuthState,
  createAdminAnimeApi,
  createAdminAnimeSyncApi,
  createAdminAuthApi,
  createAdminCategoryApi,
  createAdminCommentApi,
  createAdminDanmakuApi,
  createAdminEpisodeApi,
  createAdminEpisodeVideoApi,
  createAdminMultipartUploadApi,
  createAdminRankingApi,
  createAdminReviewApi,
  createAdminSearchApi,
  createAdminStatsApi,
  createAdminTagApi,
  createAdminUserApi,
  createAuthStore,
  createFileUploadApi,
  createHttpClient,
  createWebCategoryApi,
  createWebRankingApi,
  createWebTagApi,
  getErrorMessage,
  shouldRetryQuery,
} from "@yozora/shared";
import { toast } from "sonner";
import { useStore } from "zustand";

export const adminQueryClient = new QueryClient({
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
  channelName: "yozora-admin-auth",
  onExternalSessionSync(accountChanged) {
    if (accountChanged) {
      adminQueryClient.clear();
    } else {
      void adminQueryClient.invalidateQueries();
    }
  },
  onExternalSignOut() {
    adminQueryClient.clear();
  },
});

export const adminAuthStore = managedAuth.store;

function handleAuthInvalidated(error: ApiError) {
  const wasAuthenticated = adminAuthStore.getState().status === "authenticated";
  adminAuthStore.getState().clearSession(true);
  adminQueryClient.clear();
  if (wasAuthenticated) {
    toast.error(error.message || "管理员会话已失效，请重新登录");
  }
}

export const adminHttp = createHttpClient({
  getSessionSnapshot() {
    const state = adminAuthStore.getState();
    return {
      accessToken: state.accessToken,
      accountId: state.account?.id ?? null,
      epoch: state.sessionEpoch,
    };
  },
  async refreshSession(expectedEpoch) {
    const payload = await adminAuthApi.refresh();
    const current = adminAuthStore.getState();
    if (current.sessionEpoch !== expectedEpoch) {
      return null;
    }
    const accountChanged =
      current.account !== null && current.account.id !== payload.account.id;
    current.setSession(payload);
    if (accountChanged) {
      adminQueryClient.clear();
    }
    return {
      accessToken: payload.accessToken,
      accountId: payload.account.id,
    };
  },
  onAuthInvalidated: handleAuthInvalidated,
});

export const adminAuthApi = createAdminAuthApi(adminHttp);
export const adminFileApi = createFileUploadApi(adminHttp, "/admin/files");
export const adminUserApi = createAdminUserApi(adminHttp);
export const adminCategoryApi = createAdminCategoryApi(adminHttp);
export const adminTagApi = createAdminTagApi(adminHttp);
export const adminAnimeApi = createAdminAnimeApi(adminHttp);
export const adminAnimeSyncApi = createAdminAnimeSyncApi(adminHttp);
export const adminEpisodeApi = createAdminEpisodeApi(adminHttp);
export const adminEpisodeVideoApi = createAdminEpisodeVideoApi(adminHttp);
export const adminMultipartApi = createAdminMultipartUploadApi(adminHttp);
export const adminDanmakuApi = createAdminDanmakuApi(adminHttp);
export const adminReviewApi = createAdminReviewApi(adminHttp);
export const adminCommentApi = createAdminCommentApi(adminHttp);
export const adminSearchApi = createAdminSearchApi(adminHttp);
export const adminRankingApi = createAdminRankingApi(adminHttp);
export const adminStatsApi = createAdminStatsApi(adminHttp);
export const publicCategoryApi = createWebCategoryApi(adminHttp);
export const publicRankingApi = createWebRankingApi(adminHttp);
export const publicTagApi = createWebTagApi(adminHttp);

let bootstrapPromise: Promise<void> | null = null;

/** 冷启动静默恢复管理端会话（校验会话纪元，避免迟到结果覆盖新登录态） */
export function bootstrapAdminAuth(): Promise<void> {
  if (!bootstrapPromise) {
    const startEpoch = adminAuthStore.getState().sessionEpoch;
    bootstrapPromise = adminAuthApi
      .refresh()
      .then((payload) => {
        if (adminAuthStore.getState().sessionEpoch === startEpoch) {
          adminAuthStore.getState().setSession(payload, false);
        }
      })
      .catch(() => {
        if (adminAuthStore.getState().sessionEpoch === startEpoch) {
          adminAuthStore.getState().clearSession(false);
        }
      });
  }
  return bootstrapPromise;
}

export function useAdminAuth<T>(selector: (state: AuthState) => T): T {
  return useStore(adminAuthStore, selector);
}
