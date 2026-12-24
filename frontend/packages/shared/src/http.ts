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
} from "./types";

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
}

export interface HttpClientOptions {
  baseURL?: string;
  timeout?: number;
  getAccessToken: () => string | null;
  refreshSession: () => Promise<string | null>;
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

/** 创建带统一解包、Bearer 注入、401 单飞续期与封禁下线的请求客户端 */
export function createHttpClient(options: HttpClientOptions): HttpClient {
  const raw = axios.create({
    baseURL: options.baseURL ?? API_BASE_PATH,
    timeout: options.timeout ?? 15_000,
    withCredentials: true,
    headers: {
      "Content-Type": "application/json",
    },
    ...(options.adapter ? { adapter: options.adapter } : {}),
  });

  let inFlightRefresh: Promise<string | null> | null = null;

  const runSingleFlightRefresh = (): Promise<string | null> => {
    if (!inFlightRefresh) {
      inFlightRefresh = options.refreshSession().finally(() => {
        inFlightRefresh = null;
      });
    }
    return inFlightRefresh;
  };

  raw.interceptors.request.use((config: RetryableRequestConfig) => {
    if (!config.skipAuth) {
      const token = options.getAccessToken();
      if (token) {
        config.headers.set("Authorization", `Bearer ${token}`);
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
        options.onAuthInvalidated(apiError);
        return Promise.reject(apiError);
      }

      if (
        apiError.httpStatus === 401 &&
        config &&
        !config.skipAuthRefresh &&
        !config._retried
      ) {
        try {
          const nextToken = await runSingleFlightRefresh();
          if (nextToken) {
            config._retried = true;
            config.headers.set("Authorization", `Bearer ${nextToken}`);
            return raw.request(config);
          }
          options.onAuthInvalidated(apiError);
          return Promise.reject(apiError);
        } catch (refreshErr) {
          const normalizedRefreshErr = normalizeApiError(refreshErr);
          if (
            normalizedRefreshErr.httpStatus === 401 ||
            normalizedRefreshErr.httpStatus === 403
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
