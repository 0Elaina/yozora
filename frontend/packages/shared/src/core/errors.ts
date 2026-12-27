import axios from "axios";
import {
  API_CODES,
  type ApiFieldError,
  type ApiResponse,
  REQUEST_ID_HEADER,
} from "./protocol";

export interface ApiErrorOptions {
  code: string;
  message: string;
  httpStatus: number;
  fieldErrors?: ApiFieldError[];
  requestId?: string;
}

/** 统一业务与 HTTP 异常模型 */
export class ApiError extends Error {
  readonly code: string;
  readonly httpStatus: number;
  readonly fieldErrors: ApiFieldError[];
  readonly requestId: string | undefined;

  constructor(options: ApiErrorOptions) {
    super(options.message);
    this.name = "ApiError";
    this.code = options.code;
    this.httpStatus = options.httpStatus;
    this.fieldErrors = options.fieldErrors ?? [];
    this.requestId = options.requestId;
  }
}

export function isApiError(error: unknown): error is ApiError {
  return error instanceof ApiError;
}

function readHeader(
  headers: Record<string, unknown> | undefined,
  name: string,
): string | undefined {
  if (!headers) return undefined;
  const target = name.toLowerCase();
  for (const [key, value] of Object.entries(headers)) {
    if (key.toLowerCase() === target && typeof value === "string") {
      return value;
    }
  }
  return undefined;
}

function isApiResponsePayload(value: unknown): value is ApiResponse<unknown> {
  return (
    typeof value === "object" &&
    value !== null &&
    "code" in value &&
    typeof (value as { code: unknown }).code === "string" &&
    "message" in value &&
    typeof (value as { message: unknown }).message === "string"
  );
}

/** 将 Axios 或未知异常归一化为 ApiError */
export function normalizeApiError(error: unknown): ApiError {
  if (isApiError(error)) {
    return error;
  }

  if (axios.isAxiosError(error)) {
    const response = error.response;
    const requestId = readHeader(
      response?.headers as Record<string, unknown> | undefined,
      REQUEST_ID_HEADER,
    );

    if (response && isApiResponsePayload(response.data)) {
      return new ApiError({
        code: response.data.code,
        message: response.data.message,
        httpStatus: response.status,
        fieldErrors: Array.isArray(response.data.errors)
          ? response.data.errors
          : [],
        requestId,
      });
    }

    if (error.code === "ECONNABORTED") {
      return new ApiError({
        code: "REQUEST_TIMEOUT",
        message: "请求超时，请检查网络后重试",
        httpStatus: 0,
        requestId,
      });
    }

    if (!response) {
      return new ApiError({
        code: "NETWORK_ERROR",
        message: "网络连接异常，请稍后重试",
        httpStatus: 0,
      });
    }

    return new ApiError({
      code: API_CODES.INTERNAL_ERROR,
      message: `请求失败 (${response.status})`,
      httpStatus: response.status,
      requestId,
    });
  }

  if (error instanceof Error) {
    return new ApiError({
      code: API_CODES.INTERNAL_ERROR,
      message: error.message || "发生未知错误",
      httpStatus: 0,
    });
  }

  return new ApiError({
    code: API_CODES.INTERNAL_ERROR,
    message: "发生未知错误",
    httpStatus: 0,
  });
}

export function getErrorMessage(
  error: unknown,
  fallback = "操作失败，请稍后重试",
): string {
  if (isApiError(error)) {
    return error.message || fallback;
  }
  if (error instanceof Error && error.message) {
    return error.message;
  }
  return fallback;
}

/** 将后端参数校验错误列表映射到表单字段，返回是否命中了字段错误 */
export function applyApiFieldErrors(
  error: unknown,
  setFieldError: (field: string, message: string) => void,
): boolean {
  if (!isApiError(error) || error.fieldErrors.length === 0) {
    return false;
  }
  for (const item of error.fieldErrors) {
    setFieldError(item.field, item.message);
  }
  return true;
}

/** TanStack Query 通用重试判定：不重试 4xx 业务与鉴权错误 */
export function shouldRetryQuery(
  failureCount: number,
  error: unknown,
): boolean {
  if (failureCount >= 1) {
    return false;
  }
  if (isApiError(error) && error.httpStatus >= 400 && error.httpStatus < 500) {
    return false;
  }
  return true;
}
