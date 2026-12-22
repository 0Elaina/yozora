export const API_BASE_PATH = "/api/v1";
export const REQUEST_ID_HEADER = "X-Request-Id";
export const SUCCESS_API_CODE = "SUCCESS";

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

/** 判断后端统一响应业务码是否为成功态 */
export function isSuccessApiCode(code: string | undefined): boolean {
  return code === SUCCESS_API_CODE;
}
