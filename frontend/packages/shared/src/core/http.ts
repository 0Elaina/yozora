import axios, {
  type AxiosAdapter,
  type AxiosInstance,
  type AxiosRequestConfig,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from "axios";
import { ApiError, normalizeApiError } from "./errors";
import {
  ACCOUNT_LOCKED_CODES,
  API_BASE_PATH,
  type ApiResponse,
  isSuccessApiCode,
  REQUEST_ID_HEADER,
} from "./protocol";

export interface HttpRequestConfig extends AxiosRequestConfig {
  /** 跳过自动注入 Bearer Token（用于登录、注册、刷新、登出等匿名端点） */
  skipAuth?: boolean;
  /** 跳过 401 自动无感续期重放 */
  skipAuthRefresh?: boolean;
}

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  skipAuth?: boolean;
  skipAuthRefresh?: boolean;
  _retried?: boolean;
  _authEpoch?: number;
  _authAccountId?: string | null;
}

export interface SessionSnapshot {
  accessToken: string | null;
  accountId: string | null;
  epoch: number;
}

export interface RefreshedSession {
  accessToken: string;
  accountId: string;
}

export interface HttpClientOptions {
  baseURL?: string;
  timeout?: number;
  getSessionSnapshot: () => SessionSnapshot;
  refreshSession: (expectedEpoch: number) => Promise<RefreshedSession | null>;
  onAuthInvalidated: (error: ApiError) => void;
  adapter?: AxiosAdapter;
}

export interface HttpClient {
  readonly raw: AxiosInstance;
  get<T>(url: string, config?: HttpRequestConfig): Promise<T>;
  post<T>(url: string, data?: unknown, config?: HttpRequestConfig): Promise<T>;
  put<T>(url: string, data?: unknown, config?: HttpRequestConfig): Promise<T>;
  patch<T>(url: string, data?: unknown, config?: HttpRequestConfig): Promise<T>;
  delete<T>(url: string, config?: HttpRequestConfig): Promise<T>;
}

function readRequestId(response: AxiosResponse): string | undefined {
  const headers = response.headers as Record<string, unknown> | undefined;
  if (!headers) return undefined;
  const target = REQUEST_ID_HEADER.toLowerCase();
  for (const [key, value] of Object.entries(headers)) {
    if (key.toLowerCase() === target && typeof value === "string") {
      return value;
    }
  }
  return undefined;
}

function unwrapResponse<T>(response: AxiosResponse<ApiResponse<T>>): T {
  const body = response.data;
  if (!body || typeof body !== "object" || !("code" in body)) {
    throw new ApiError({
      code: "INVALID_RESPONSE",
      message: "服务端返回了无法识别的响应格式",
      httpStatus: response.status,
      requestId: readRequestId(response),
    });
  }

  if (!isSuccessApiCode(body.code)) {
    throw new ApiError({
      code: body.code,
      message: body.message || "请求处理失败",
      httpStatus: response.status,
      fieldErrors: Array.isArray(body.errors) ? body.errors : [],
      requestId: readRequestId(response),
    });
  }

  return body.data as T;
}

/** 创建带统一解包、Bearer 注入、会话围栏 401 单飞续期与封禁下线的请求客户端 */
export function createHttpClient(options: HttpClientOptions): HttpClient {
  const raw = axios.create({
    baseURL: options.baseURL ?? API_BASE_PATH,
    timeout: options.timeout ?? 15_000,
    withCredentials: true,
    paramsSerializer: { indexes: null },
    headers: {
      "Content-Type": "application/json",
    },
    ...(options.adapter ? { adapter: options.adapter } : {}),
  });

  let inFlightRefresh: {
    epoch: number;
    promise: Promise<RefreshedSession | null>;
  } | null = null;

  const runSingleFlightRefresh = (
    expectedEpoch: number,
  ): Promise<RefreshedSession | null> => {
    if (!inFlightRefresh || inFlightRefresh.epoch !== expectedEpoch) {
      const promise = options.refreshSession(expectedEpoch).finally(() => {
        if (inFlightRefresh?.promise === promise) {
          inFlightRefresh = null;
        }
      });
      inFlightRefresh = { epoch: expectedEpoch, promise };
    }
    return inFlightRefresh.promise;
  };

  const matchesCurrentSession = (
    config: RetryableRequestConfig | undefined,
  ): boolean => {
    if (!config || config._authEpoch === undefined || !config._authAccountId) {
      return false;
    }
    const current = options.getSessionSnapshot();
    return (
      current.epoch === config._authEpoch &&
      current.accountId === config._authAccountId
    );
  };

  raw.interceptors.request.use((config: RetryableRequestConfig) => {
    if (!config.skipAuth) {
      const snapshot = options.getSessionSnapshot();
      config._authEpoch = snapshot.epoch;
      config._authAccountId = snapshot.accountId;
      if (snapshot.accessToken) {
        config.headers.set("Authorization", `Bearer ${snapshot.accessToken}`);
      }
    }
    return config;
  });

  raw.interceptors.response.use(
    (response) => response,
    async (error: unknown) => {
      const apiError = normalizeApiError(error);
      const config = axios.isAxiosError(error)
        ? (error.config as RetryableRequestConfig | undefined)
        : undefined;

      if (
        apiError.httpStatus === 403 &&
        ACCOUNT_LOCKED_CODES.has(apiError.code) &&
        !config?.skipAuthRefresh
      ) {
        if (matchesCurrentSession(config)) {
          options.onAuthInvalidated(apiError);
        }
        return Promise.reject(apiError);
      }

      if (
        apiError.httpStatus === 401 &&
        config &&
        !config.skipAuthRefresh &&
        !config._retried
      ) {
        if (!matchesCurrentSession(config)) {
          return Promise.reject(apiError);
        }

        const requestEpoch = config._authEpoch as number;
        const requestAccountId = config._authAccountId as string;

        try {
          const refreshed = await runSingleFlightRefresh(requestEpoch);
          if (
            refreshed &&
            refreshed.accountId === requestAccountId &&
            matchesCurrentSession(config)
          ) {
            config._retried = true;
            config.headers.set(
              "Authorization",
              `Bearer ${refreshed.accessToken}`,
            );
            return raw.request(config);
          }
          if (!refreshed && matchesCurrentSession(config)) {
            options.onAuthInvalidated(apiError);
          }
          return Promise.reject(apiError);
        } catch (refreshErr) {
          const normalizedRefreshErr = normalizeApiError(refreshErr);
          if (
            (normalizedRefreshErr.httpStatus === 401 ||
              normalizedRefreshErr.httpStatus === 403) &&
            matchesCurrentSession(config)
          ) {
            options.onAuthInvalidated(normalizedRefreshErr);
          }
          return Promise.reject(normalizedRefreshErr);
        }
      }

      return Promise.reject(apiError);
    },
  );

  return {
    raw,
    async get<T>(url: string, config?: HttpRequestConfig): Promise<T> {
      const res = await raw.get<ApiResponse<T>>(url, config);
      return unwrapResponse(res);
    },
    async post<T>(
      url: string,
      data?: unknown,
      config?: HttpRequestConfig,
    ): Promise<T> {
      const res = await raw.post<ApiResponse<T>>(url, data, config);
      return unwrapResponse(res);
    },
    async put<T>(
      url: string,
      data?: unknown,
      config?: HttpRequestConfig,
    ): Promise<T> {
      const res = await raw.put<ApiResponse<T>>(url, data, config);
      return unwrapResponse(res);
    },
    async patch<T>(
      url: string,
      data?: unknown,
      config?: HttpRequestConfig,
    ): Promise<T> {
      const res = await raw.patch<ApiResponse<T>>(url, data, config);
      return unwrapResponse(res);
    },
    async delete<T>(url: string, config?: HttpRequestConfig): Promise<T> {
      const res = await raw.delete<ApiResponse<T>>(url, config);
      return unwrapResponse(res);
    },
  };
}
