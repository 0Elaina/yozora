import { AxiosHeaders, type AxiosResponse } from "axios";
import { describe, expect, it, vi } from "vitest";
import { createHttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { formatFileSize } from "./api";
import {
  createAdminMultipartUploadApi,
  VIDEO_UPLOAD_MAX_BYTES,
  validateVideoFile,
} from "./multipart";

describe("multipart video upload", () => {
  it("前置校验视频扩展名与体积上限，并格式化 GB 体积", () => {
    expect(validateVideoFile({ name: "ep01.mkv", size: 1024 })).toBeNull();
    expect(validateVideoFile({ name: "OP.MP4", size: 1024 })).toBeNull();
    expect(validateVideoFile({ name: "clip.mov", size: 1024 })).toBeNull();
    expect(validateVideoFile({ name: "bad.avi", size: 1024 })).toContain(
      "仅支持",
    );
    expect(validateVideoFile({ name: "empty.mp4", size: 0 })).toContain("为空");
    expect(
      validateVideoFile({ name: "huge.mkv", size: VIDEO_UPLOAD_MAX_BYTES + 1 }),
    ).toContain("5.00 GB");
    expect(formatFileSize(2.5 * 1024 * 1024 * 1024)).toBe("2.50 GB");
  });

  it("按 init -> presign -> 无凭证分片 PUT -> complete 完成多片直传并支持单分片重试", async () => {
    const file = new File([new Uint8Array(25)], "ep01.mkv", { type: "" });
    const putAttempts = new Map<number, number>();
    const capturedAuthHeaders: unknown[] = [];
    let completedBody: unknown = null;

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-secret-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url === "/admin/files/multipart/init") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                sessionId: "sess-100",
                partSize: 10,
                totalParts: 3,
                expiresAt: "2099-01-01T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-100/parts/presign") {
          const parsed = JSON.parse(String(config.data)) as {
            partNumbers: number[];
          };
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: parsed.partNumbers.map((partNumber) => ({
                partNumber,
                uploadUrl: `http://localhost:9000/yozora-private/v.mkv?partNumber=${partNumber}`,
                method: "PUT",
                expiresAt: "2099-01-01T00:00:00Z",
              })),
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-100/complete") {
          completedBody = JSON.parse(String(config.data));
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                id: "file-999",
                category: "VIDEO",
                visibility: "PRIVATE",
                objectKey: "videos/2026/12/v.mkv",
                url: null,
                originalName: "ep01.mkv",
                contentType: "video/x-matroska",
                fileSize: 25,
                status: "AVAILABLE",
                uploaderId: "1",
                uploaderType: "ADMIN",
                boundAt: null,
                createdAt: "2026-12-31T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        throw new Error(`Unexpected URL: ${config.url}`);
      },
    });

    const api = createAdminMultipartUploadApi(http, {
      putAdapter: async (config) => {
        const headers = new AxiosHeaders(config.headers);
        capturedAuthHeaders.push(headers.get("Authorization"));
        const partNumber = Number(
          new URL(config.url ?? "").searchParams.get("partNumber"),
        );
        const attempts = (putAttempts.get(partNumber) ?? 0) + 1;
        putAttempts.set(partNumber, attempts);
        if (partNumber === 2 && attempts === 1) {
          throw new Error("transient network error");
        }
        return {
          status: 200,
          statusText: "OK",
          headers: { ETag: `"etag-${partNumber}"` },
          config,
          data: "",
        } satisfies AxiosResponse;
      },
    });

    const result = await api.uploadMultipartFile(file, {
      concurrency: 2,
      presignBatchSize: 2,
    });

    expect(result.id).toBe("file-999");
    expect(putAttempts.get(2)).toBe(2);
    expect(capturedAuthHeaders.every((h) => h === undefined)).toBe(true);
    expect(completedBody).toEqual({
      parts: [
        { partNumber: 1, etag: '"etag-1"' },
        { partNumber: 2, etag: '"etag-2"' },
        { partNumber: 3, etag: '"etag-3"' },
      ],
    });
  });

  it("传入 resumeSessionId 时通过 GET /parts 跳过已上传分片并续传剩余分片", async () => {
    const file = new File([new Uint8Array(25)], "ep02.mp4", {
      type: "video/mp4",
    });
    const presignedNumbers: number[] = [];
    let initCalled = false;

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url === "/admin/files/multipart/init") {
          initCalled = true;
        }
        if (config.url === "/admin/files/multipart/sess-old/parts") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                sessionId: "sess-old",
                status: "INITIATED",
                originalName: "ep02.mp4",
                contentType: "video/mp4",
                fileSize: 25,
                partSize: 10,
                totalParts: 3,
                expiresAt: "2099-01-01T00:00:00Z",
                uploadedParts: [
                  { partNumber: 1, etag: "etag-1", size: 10 },
                  { partNumber: 2, etag: "etag-2", size: 10 },
                ],
              },
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-old/parts/presign") {
          const parsed = JSON.parse(String(config.data)) as {
            partNumbers: number[];
          };
          presignedNumbers.push(...parsed.partNumbers);
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: parsed.partNumbers.map((partNumber) => ({
                partNumber,
                uploadUrl: `http://localhost:9000/yozora-private/v.mp4?partNumber=${partNumber}`,
                method: "PUT",
                expiresAt: "2099-01-01T00:00:00Z",
              })),
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-old/complete") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                id: "file-resumed",
                category: "VIDEO",
                visibility: "PRIVATE",
                objectKey: "videos/2026/12/v.mp4",
                url: null,
                originalName: "ep02.mp4",
                contentType: "video/mp4",
                fileSize: 25,
                status: "AVAILABLE",
                uploaderId: "1",
                uploaderType: "ADMIN",
                boundAt: null,
                createdAt: "2026-12-31T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        throw new Error(`Unexpected URL: ${config.url}`);
      },
    });

    const api = createAdminMultipartUploadApi(http, {
      putAdapter: async (config) =>
        ({
          status: 200,
          statusText: "OK",
          headers: { etag: "etag-3" },
          config,
          data: "",
        }) satisfies AxiosResponse,
    });

    const result = await api.uploadMultipartFile(file, {
      resumeSessionId: "sess-old",
    });

    expect(initCalled).toBe(false);
    expect(presignedNumbers).toEqual([3]);
    expect(result.id).toBe("file-resumed");
  });

  it("合片丢响应后凭保存的分片清单直接重试幂等 complete，且 listParts 返回 FILE_INVALID_STATUS 不重建会话", async () => {
    const file = new File([new Uint8Array(20)], "ep03.mkv", { type: "" });
    const calledUrls: string[] = [];

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        calledUrls.push(config.url ?? "");
        if (config.url === "/admin/files/multipart/sess-merge/complete") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                id: "file-merged",
                category: "VIDEO",
                visibility: "PRIVATE",
                objectKey: "videos/2026/12/v.mkv",
                url: null,
                originalName: "ep03.mkv",
                contentType: "video/x-matroska",
                fileSize: 20,
                status: "AVAILABLE",
                uploaderId: "1",
                uploaderType: "ADMIN",
                boundAt: null,
                createdAt: "2026-12-31T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        return {
          status: 409,
          statusText: "Conflict",
          headers: {},
          config,
          data: {
            code: API_CODES.FILE_INVALID_STATUS,
            message: "分片对象已合并待确认，请直接重试合片确认",
          },
        } satisfies AxiosResponse;
      },
    });

    const api = createAdminMultipartUploadApi(http);
    const merged = await api.uploadMultipartFile(file, {
      resumeSessionId: "sess-merge",
      resumeCompletedParts: [
        { partNumber: 1, etag: "e1" },
        { partNumber: 2, etag: "e2" },
      ],
    });
    expect(merged.id).toBe("file-merged");
    expect(calledUrls).toEqual(["/admin/files/multipart/sess-merge/complete"]);

    calledUrls.length = 0;
    await expect(
      api.uploadMultipartFile(file, { resumeSessionId: "sess-invalid" }),
    ).rejects.toMatchObject({ code: API_CODES.FILE_INVALID_STATUS });
    expect(calledUrls).toEqual(["/admin/files/multipart/sess-invalid/parts"]);
  });

  it("合片重放返回 FILE_PART_INCOMPLETE 时丢弃旧清单并回退到 listParts 查片补传", async () => {
    const file = new File([new Uint8Array(20)], "ep03b.mkv", { type: "" });
    const calledUrls: string[] = [];
    let completeAttempt = 0;

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        calledUrls.push(config.url ?? "");
        if (config.url === "/admin/files/multipart/sess-fix/complete") {
          completeAttempt += 1;
          if (completeAttempt === 1) {
            return {
              status: 409,
              statusText: "Conflict",
              headers: {},
              config,
              data: {
                code: API_CODES.FILE_PART_INCOMPLETE,
                message: "分片未完整上传或校验不匹配",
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
                id: "file-repaired",
                category: "VIDEO",
                visibility: "PRIVATE",
                objectKey: "videos/2026/12/v.mkv",
                url: null,
                originalName: "ep03b.mkv",
                contentType: "video/x-matroska",
                fileSize: 20,
                status: "AVAILABLE",
                uploaderId: "1",
                uploaderType: "ADMIN",
                boundAt: null,
                createdAt: "2026-12-31T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-fix/parts") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                sessionId: "sess-fix",
                status: "INITIATED",
                originalName: "ep03b.mkv",
                contentType: "video/x-matroska",
                fileSize: 20,
                partSize: 10,
                totalParts: 2,
                expiresAt: "2099-01-01T00:00:00Z",
                uploadedParts: [{ partNumber: 1, etag: "e1", size: 10 }],
              },
            },
          } satisfies AxiosResponse;
        }
        if (config.url === "/admin/files/multipart/sess-fix/parts/presign") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: [
                {
                  partNumber: 2,
                  uploadUrl:
                    "http://localhost:9000/yozora-private/v.mkv?partNumber=2",
                  method: "PUT",
                  expiresAt: "2099-01-01T00:00:00Z",
                },
              ],
            },
          } satisfies AxiosResponse;
        }
        throw new Error(`Unexpected URL: ${config.url}`);
      },
    });

    const api = createAdminMultipartUploadApi(http, {
      putAdapter: async (config) =>
        ({
          status: 200,
          statusText: "OK",
          headers: { etag: "e2-fixed" },
          config,
          data: "",
        }) satisfies AxiosResponse,
    });

    const repaired = await api.uploadMultipartFile(file, {
      resumeSessionId: "sess-fix",
      resumeCompletedParts: [
        { partNumber: 1, etag: "e1" },
        { partNumber: 2, etag: "bad-etag" },
      ],
    });
    expect(repaired.id).toBe("file-repaired");
    expect(calledUrls).toEqual([
      "/admin/files/multipart/sess-fix/complete",
      "/admin/files/multipart/sess-fix/parts",
      "/admin/files/multipart/sess-fix/parts/presign",
      "/admin/files/multipart/sess-fix/complete",
    ]);
  });

  it("单片终态失败时立即中止同批在途 worker 并等待全部退出后再拒绝，不继续派发后续分片", async () => {
    const file = new File([new Uint8Array(40)], "ep04.mp4", {
      type: "video/mp4",
    });
    const dispatchedParts: number[] = [];
    let siblingSettled = false;

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url === "/admin/files/multipart/init") {
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                sessionId: "sess-abort",
                partSize: 10,
                totalParts: 4,
                expiresAt: "2099-01-01T00:00:00Z",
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
            data: [1, 2, 3, 4].map((partNumber) => ({
              partNumber,
              uploadUrl: `http://localhost:9000/yozora-private/v.mp4?partNumber=${partNumber}`,
              method: "PUT",
              expiresAt: "2099-01-01T00:00:00Z",
            })),
          },
        } satisfies AxiosResponse;
      },
    });

    const api = createAdminMultipartUploadApi(http, {
      putAdapter: (config) =>
        new Promise((resolve, reject) => {
          const partNumber = Number(
            new URL(config.url ?? "").searchParams.get("partNumber"),
          );
          dispatchedParts.push(partNumber);
          if (partNumber === 1) {
            reject(new Error("fatal part 1 failure"));
            return;
          }
          const abortSignal = config.signal as AbortSignal | undefined;
          const finishAbort = () => {
            siblingSettled = true;
            reject(new Error("aborted"));
          };
          if (abortSignal?.aborted) {
            finishAbort();
            return;
          }
          abortSignal?.addEventListener("abort", finishAbort, { once: true });
          setTimeout(() => {
            resolve({
              status: 200,
              statusText: "OK",
              headers: { ETag: `"e-${partNumber}"` },
              config,
              data: "",
            } satisfies AxiosResponse);
          }, 50);
        }),
    });

    await expect(
      api.uploadMultipartFile(file, {
        concurrency: 2,
        maxPartRetries: 0,
      }),
    ).rejects.toMatchObject({ code: "STORAGE_UPLOAD_FAILED" });

    expect(siblingSettled).toBe(true);
    expect(dispatchedParts).toEqual([1, 2]);
  });

  it("init 返回前被取消时不回调 onSessionReady 并归一化为 UPLOAD_CANCELLED", async () => {
    const file = new File([new Uint8Array(10)], "ep05.mp4", {
      type: "video/mp4",
    });
    const controller = new AbortController();
    const onSessionReady = vi.fn();

    const http = createHttpClient({
      getSessionSnapshot: () => ({
        accessToken: "admin-token",
        accountId: "1",
        epoch: 1,
      }),
      refreshSession: vi.fn(async () => null),
      onAuthInvalidated: vi.fn(),
      adapter: async (config) => {
        if (config.url === "/admin/files/multipart/init") {
          controller.abort();
          return {
            status: 200,
            statusText: "OK",
            headers: {},
            config,
            data: {
              code: API_CODES.SUCCESS,
              message: "响应成功",
              data: {
                sessionId: "sess-orphan",
                partSize: 10,
                totalParts: 1,
                expiresAt: "2099-01-01T00:00:00Z",
              },
            },
          } satisfies AxiosResponse;
        }
        throw new Error(`Unexpected URL: ${config.url}`);
      },
    });

    const api = createAdminMultipartUploadApi(http);
    await expect(
      api.uploadMultipartFile(file, {
        signal: controller.signal,
        onSessionReady,
      }),
    ).rejects.toMatchObject({ code: "UPLOAD_CANCELLED" });

    expect(onSessionReady).not.toHaveBeenCalled();
  });
});
