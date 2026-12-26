import { AxiosHeaders, type AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import {
  API_CODES,
  ApiError,
  createFileUploadApi,
  createHttpClient,
  USER_UPLOAD_MAX_BYTES,
  validateImageFile,
} from "../index";

describe("file upload", () => {
  it("前置校验图片类型与大小限制", () => {
    expect(
      validateImageFile(
        { type: "image/webp", size: 1024 },
        USER_UPLOAD_MAX_BYTES,
      ),
    ).toBeNull();
    expect(
      validateImageFile(
        { type: "image/jpg", size: 1024 },
        USER_UPLOAD_MAX_BYTES,
      ),
    ).toBeNull();
    expect(
      validateImageFile(
        { type: "image/gif", size: 1024 },
        USER_UPLOAD_MAX_BYTES,
      ),
    ).toContain("仅支持");
    expect(
      validateImageFile(
        { type: "image/png", size: USER_UPLOAD_MAX_BYTES + 1 },
        USER_UPLOAD_MAX_BYTES,
      ),
    ).toContain("5.0 MB");
  });

  it("执行 presign -> 无凭证直传 PUT -> complete 三步直传且不泄露认证头", async () => {
    const apiCalls: string[] = [];
    const putCaptured: Array<{
      url?: string;
      method?: string;
      withCredentials?: boolean;
      authHeader?: unknown;
      contentType?: unknown;
    }> = [];

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "secret-user-token",
        accountId: "1001",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        apiCalls.push(config.url ?? "");
        if (config.url === "/files/uploads/presign") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                fileId: "9001",
                uploadUrl:
                  "http://localhost:9000/yozora-private/staging/images/9001.webp?sig=abc",
                method: "PUT",
                headers: { "Content-Type": "image/webp" },
                expiresAt: "2026-12-26T14:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: {
            code: API_CODES.SUCCESS,
            message: "响应成功",
            data: {
              id: "9001",
              category: "IMAGE",
              visibility: "PUBLIC",
              objectKey: "images/2026/12/9001.webp",
              url: "http://localhost:9000/yozora-public/images/2026/12/9001.webp",
              originalName: "avatar.webp",
              contentType: "image/webp",
              fileSize: 12,
              status: "AVAILABLE",
              uploaderId: "1001",
              uploaderType: "USER",
              boundAt: null,
              createdAt: "2026-12-26T13:00:00Z",
            },
          },
        } satisfies AxiosResponse;
      },
    });

    const fileApi = createFileUploadApi(http, "/files", {
      putAdapter: async (config) => {
        const headers = new AxiosHeaders(config.headers);
        putCaptured.push({
          url: config.url,
          method: config.method,
          withCredentials: config.withCredentials,
          authHeader: headers.get("Authorization"),
          contentType: headers.getContentType(),
        });
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: "",
        } satisfies AxiosResponse;
      },
    });

    const onProgress = vi.fn();
    const file = new File(["mock-content"], "avatar.webp", {
      type: "image/webp",
    });

    const uploaded = await fileApi.uploadFile(file, { onProgress });

    expect(apiCalls).toEqual([
      "/files/uploads/presign",
      "/files/uploads/9001/complete",
    ]);
    expect(putCaptured).toHaveLength(1);
    expect(putCaptured[0]).toMatchObject({
      method: "put",
      withCredentials: false,
      authHeader: undefined,
    });
    expect(String(putCaptured[0]?.contentType)).toContain("image/webp");
    expect(onProgress).toHaveBeenCalledWith(100);
    expect(uploaded.id).toBe("9001");
    expect(uploaded.url).toContain("9001.webp");
  });

  it("对象存储直传失败时抛出 STORAGE_UPLOAD_FAILED 而不调用 complete", async () => {
    const completeCalled = vi.fn();
    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "tok",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url?.endsWith("/complete")) {
          completeCalled();
        }
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: {
            code: API_CODES.SUCCESS,
            message: "响应成功",
            data: {
              fileId: "9002",
              uploadUrl:
                "http://localhost:9000/yozora-private/staging/9002.png",
              method: "PUT",
              headers: { "Content-Type": "image/png" },
              expiresAt: "2026-12-26T14:00:00Z",
            },
          },
        } satisfies AxiosResponse;
      },
    });

    const fileApi = createFileUploadApi(http, "/admin/files", {
      putAdapter: async () => {
        throw new Error("S3 unreachable");
      },
    });

    const file = new File(["png"], "cover.png", { type: "image/png" });
    await expect(fileApi.uploadFile(file)).rejects.toMatchObject({
      code: "STORAGE_UPLOAD_FAILED",
    });
    await expect(fileApi.uploadFile(file)).rejects.toBeInstanceOf(ApiError);
    expect(completeCalled).not.toHaveBeenCalled();
  });

  it("直传携带默认超时并在 AbortSignal 取消时跳过 complete", async () => {
    const completeCalled = vi.fn();
    let capturedTimeout: number | undefined;
    const controller = new AbortController();

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "tok",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url?.endsWith("/complete")) {
          completeCalled();
        }
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: {
            code: API_CODES.SUCCESS,
            message: "响应成功",
            data: {
              fileId: "9003",
              uploadUrl:
                "http://localhost:9000/yozora-private/staging/9003.png",
              method: "PUT",
              headers: { "Content-Type": "image/png" },
              expiresAt: "2026-12-26T14:00:00Z",
            },
          },
        } satisfies AxiosResponse;
      },
    });

    const fileApi = createFileUploadApi(http, "/files", {
      putAdapter: async (config) => {
        capturedTimeout = config.timeout;
        controller.abort();
        return {
          status: 200,
          statusText: "OK",
          headers: {},
          config,
          data: "",
        } satisfies AxiosResponse;
      },
    });

    const file = new File(["png"], "avatar.png", { type: "image/png" });
    await expect(
      fileApi.uploadFile(file, { signal: controller.signal }),
    ).rejects.toMatchObject({ code: "UPLOAD_CANCELLED" });
    expect(capturedTimeout).toBe(60_000);
    expect(completeCalled).not.toHaveBeenCalled();
  });
});
