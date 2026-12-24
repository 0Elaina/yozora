import { MutationCache, QueryClient } from "@tanstack/react-query";
import {
  type ApiError,
  type AuthState,
  createAdminAuthApi,
  createAuthStore,
  createHttpClient,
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
  onExternalSessionSync() {
    void adminQueryClient.invalidateQueries();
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
  getAccessToken: () => adminAuthStore.getState().accessToken,
  async refreshSession() {
    const payload = await adminAuthApi.refresh();
    adminAuthStore.getState().setSession(payload);
    return payload.accessToken;
  },
  onAuthInvalidated: handleAuthInvalidated,
});

export const adminAuthApi = createAdminAuthApi(adminHttp);

let bootstrapPromise: Promise<void> | null = null;

/** 冷启动静默恢复管理端会话（由阻塞式路由守卫承接后续放行或跳转登录） */
export function bootstrapAdminAuth(): Promise<void> {
  if (!bootstrapPromise) {
    bootstrapPromise = adminAuthApi
      .refresh()
      .then((payload) => {
        adminAuthStore.getState().setSession(payload, false);
      })
      .catch(() => {
        adminAuthStore.getState().clearSession(false);
      });
  }
  return bootstrapPromise;
}

export function useAdminAuth<T>(selector: (state: AuthState) => T): T {
  return useStore(adminAuthStore, selector);
}
