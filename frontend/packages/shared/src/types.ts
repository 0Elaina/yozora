export const API_BASE_PATH = "/api/v1";
export const REQUEST_ID_HEADER = "X-Request-Id";
export const SUCCESS_API_CODE = "SUCCESS";

export const API_CODES = {
  SUCCESS: "SUCCESS",
  BAD_REQUEST: "BAD_REQUEST",
  VALIDATION_FAILED: "VALIDATION_FAILED",
  UNAUTHORIZED: "UNAUTHORIZED",
  FORBIDDEN: "FORBIDDEN",
  NOT_FOUND: "NOT_FOUND",
  CONFLICT: "CONFLICT",
  TOO_MANY_REQUESTS: "TOO_MANY_REQUESTS",
  INTERNAL_ERROR: "INTERNAL_ERROR",
  SERVICE_UNAVAILABLE: "SERVICE_UNAVAILABLE",
  USERNAME_ALREADY_EXISTS: "USERNAME_ALREADY_EXISTS",
  INVALID_CREDENTIALS: "INVALID_CREDENTIALS",
  ACCOUNT_BANNED: "ACCOUNT_BANNED",
  ACCOUNT_DISABLED: "ACCOUNT_DISABLED",
  LOGIN_ATTEMPTS_EXCEEDED: "LOGIN_ATTEMPTS_EXCEEDED",
  REFRESH_TOKEN_INVALID: "REFRESH_TOKEN_INVALID",
  SESSION_NOT_FOUND: "SESSION_NOT_FOUND",
  USER_NOT_FOUND: "USER_NOT_FOUND",
  AVATAR_FILE_INVALID: "AVATAR_FILE_INVALID",
  INVALID_CURRENT_PASSWORD: "INVALID_CURRENT_PASSWORD",
  PASSWORD_UNCHANGED: "PASSWORD_UNCHANGED",
  FILE_NOT_FOUND: "FILE_NOT_FOUND",
  FILE_SIZE_EXCEEDED: "FILE_SIZE_EXCEEDED",
  FILE_TYPE_NOT_SUPPORTED: "FILE_TYPE_NOT_SUPPORTED",
  FILE_CONTENT_INVALID: "FILE_CONTENT_INVALID",
} as const;

export const ACCOUNT_LOCKED_CODES: ReadonlySet<string> = new Set([
  API_CODES.ACCOUNT_BANNED,
  API_CODES.ACCOUNT_DISABLED,
]);

export type AccountType = "USER" | "ADMIN";
export type AccountRole = "USER" | "ADMIN" | "SUPER_ADMIN";

export interface AccountSummary {
  id: string;
  accountType: AccountType;
  username: string;
  nickname: string;
  avatarUrl: string | null;
  role: AccountRole;
}

export interface AuthTokenPayload {
  accessToken: string;
  expiresIn: number;
  refreshExpiresIn: number;
  account: AccountSummary;
}

export interface ApiFieldError {
  field: string;
  message: string;
}

export interface ApiResponse<T = unknown> {
  code: string;
  message: string;
  data?: T;
  errors?: ApiFieldError[];
}

export interface PageResult<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface PageParams {
  page?: number;
  size?: number;
}

/** 判断后端统一响应业务码是否为成功态 */
export function isSuccessApiCode(code: string | undefined): boolean {
  return code === SUCCESS_API_CODE;
}
