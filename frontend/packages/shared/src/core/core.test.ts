import { AxiosError, AxiosHeaders } from "axios";
import { describe, expect, it, vi } from "vitest";
import {
  API_CODES,
  ApiError,
  applyApiFieldErrors,
  formatDuration,
  getAvatarFallback,
  isSuccessApiCode,
  normalizeApiError,
  SUCCESS_API_CODE,
  sanitizeRedirectPath,
  shouldRetryQuery,
} from "../index";

describe("protocol", () => {
  it("仅在业务码为 SUCCESS 时返回 true", () => {
    expect(isSuccessApiCode(SUCCESS_API_CODE)).toBe(true);
    expect(isSuccessApiCode("UNAUTHORIZED")).toBe(false);
    expect(isSuccessApiCode(undefined)).toBe(false);
  });
});

describe("errors", () => {
  it("将后端 ApiResponse AxiosError 归一化为带字段错误与请求 ID 的 ApiError", () => {
    const axiosError = new AxiosError("Request failed", "ERR_BAD_REQUEST");
    axiosError.response = {
      status: 400,
      statusText: "Bad Request",
      headers: { "x-request-id": "req-123" },
      config: { headers: new AxiosHeaders() },
      data: {
        code: API_CODES.VALIDATION_FAILED,
        message: "参数校验失败",
        errors: [{ field: "username", message: "用户名不能为空" }],
      },
    };

    const normalized = normalizeApiError(axiosError);
    expect(normalized).toBeInstanceOf(ApiError);
    expect(normalized.code).toBe(API_CODES.VALIDATION_FAILED);
    expect(normalized.httpStatus).toBe(400);
    expect(normalized.requestId).toBe("req-123");
    expect(normalized.fieldErrors).toEqual([
      { field: "username", message: "用户名不能为空" },
    ]);

    const setError = vi.fn();
    expect(applyApiFieldErrors(normalized, setError)).toBe(true);
    expect(setError).toHaveBeenCalledWith("username", "用户名不能为空");
  });

  it("4xx 客户端错误不重试，5xx 或网络错误允许重试一次", () => {
    const badReq = new ApiError({
      code: API_CODES.BAD_REQUEST,
      message: "参数错误",
      httpStatus: 400,
    });
    const serverErr = new ApiError({
      code: API_CODES.INTERNAL_ERROR,
      message: "服务异常",
      httpStatus: 500,
    });

    expect(shouldRetryQuery(0, badReq)).toBe(false);
    expect(shouldRetryQuery(0, serverErr)).toBe(true);
    expect(shouldRetryQuery(1, serverErr)).toBe(false);
  });
});

describe("utils", () => {
  it("清洗开放重定向与认证页回跳死循环", () => {
    expect(sanitizeRedirectPath("/animes/123?tab=comments")).toBe(
      "/animes/123?tab=comments",
    );
    expect(sanitizeRedirectPath("//evil.example")).toBe("/");
    expect(sanitizeRedirectPath("https://evil.example")).toBe("/");
    expect(sanitizeRedirectPath("/\\evil.example")).toBe("/");
    expect(sanitizeRedirectPath("/login?redirect=/me")).toBe("/");
    expect(sanitizeRedirectPath("/register")).toBe("/");
  });

  it("提取头像缺省首字", () => {
    expect(getAvatarFallback("夜空旅人")).toBe("夜");
    expect(getAvatarFallback("yozora")).toBe("YO");
    expect(getAvatarFallback("")).toBe("Y");
  });

  it("格式化播放时长", () => {
    expect(formatDuration(null)).toBe("-");
    expect(formatDuration(0)).toBe("00:00");
    expect(formatDuration(1440)).toBe("24:00");
    expect(formatDuration(3661)).toBe("1:01:01");
  });
});
