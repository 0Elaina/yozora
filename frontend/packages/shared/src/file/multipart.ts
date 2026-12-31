import axios, { type AxiosAdapter } from "axios";
import { ApiError, isApiError, normalizeApiError } from "../core/errors";
import type { HttpClient } from "../core/http";
import { API_CODES } from "../core/protocol";
import { type FileObject, formatFileSize } from "./api";

export const ALLOWED_VIDEO_EXTENSIONS = [
  "mp4",
  "m4v",
  "mkv",
  "webm",
  "mov",
] as const;

export const VIDEO_FILE_ACCEPT =
  ".mp4,.m4v,.mkv,.webm,.mov,video/mp4,video/x-matroska,video/webm,video/quicktime";

export const VIDEO_UPLOAD_MAX_BYTES = 5 * 1024 * 1024 * 1024;
export const DEFAULT_MULTIPART_CONCURRENCY = 3;
export const DEFAULT_PRESIGN_BATCH_SIZE = 50;
export const DEFAULT_PART_MAX_RETRIES = 2;
export const DEFAULT_PART_PUT_TIMEOUT_MS = 180_000;

export type MultipartSessionStatus = "INITIATED" | "COMPLETED";

export interface InitMultipartUploadParams {
  originalName: string;
  contentType?: string;
  fileSize: number;
}

export interface InitMultipartUploadResult {
  sessionId: string;
  partSize: number;
  totalParts: number;
  expiresAt: string;
}

export interface PresignedPartItem {
  partNumber: number;
  uploadUrl: string;
  method: string;
  expiresAt: string;
}

export interface UploadedPartItem {
  partNumber: number;
  etag: string;
  size: number;
}

export interface MultipartSessionParts {
  sessionId: string;
  status: MultipartSessionStatus;
  originalName: string;
  contentType: string;
  fileSize: number;
  partSize: number;
  totalParts: number;
  expiresAt: string;
  uploadedParts: UploadedPartItem[];
}

export interface CompletedPartParam {
  partNumber: number;
  etag: string;
}

export interface MultipartUploadProgress {
  phase: "initializing" | "uploading" | "completing";
  sessionId: string;
  uploadedBytes: number;
  totalBytes: number;
  percent: number;
  uploadedParts: number;
  totalParts: number;
  bytesPerSecond: number;
  resumedParts: number;
}

export interface PendingMultipartComplete {
  sessionId: string;
  parts: CompletedPartParam[];
}

export interface MultipartUploadOptions {
  /** 可选断点续传会话 ID；不存在或已过期时自动回退为新建会话 */
  resumeSessionId?: string | null;
  /** 可选合片重试清单（前一次 complete 超时或丢响应时直接重放幂等合片，避免重传原片） */
  resumeCompletedParts?: CompletedPartParam[] | null;
  concurrency?: number;
  presignBatchSize?: number;
  maxPartRetries?: number;
  partTimeoutMs?: number;
  signal?: AbortSignal;
  onSessionReady?: (session: InitMultipartUploadResult) => void;
  onBeforeComplete?: (pending: PendingMultipartComplete) => void;
  onProgress?: (progress: MultipartUploadProgress) => void;
}

export interface MultipartUploadApiOptions {
  /** 测试专用分片直传适配器 */
  putAdapter?: AxiosAdapter;
}

/** 提取小写文件扩展名（不含前导点） */
export function extractFileExtension(fileName: string): string {
  const trimmed = fileName.trim();
  const dotIndex = trimmed.lastIndexOf(".");
  if (dotIndex <= 0 || dotIndex === trimmed.length - 1) {
    return "";
  }
  return trimmed.slice(dotIndex + 1).toLowerCase();
}

/** 前置校验视频文件格式与体积上限，合规返回 null，否则返回错误提示 */
export function validateVideoFile(
  file: Pick<File, "name" | "size">,
  maxSizeBytes = VIDEO_UPLOAD_MAX_BYTES,
): string | null {
  const ext = extractFileExtension(file.name);
  if (
    !ALLOWED_VIDEO_EXTENSIONS.includes(
      ext as (typeof ALLOWED_VIDEO_EXTENSIONS)[number],
    )
  ) {
    return "仅支持 MP4、M4V、MKV、WebM、MOV 格式视频";
  }
  if (file.size <= 0) {
    return "文件内容为空，请重新选择";
  }
  if (file.size > maxSizeBytes) {
    return `视频大小不能超过 ${formatFileSize(maxSizeBytes)}`;
  }
  return null;
}

function readEtagHeader(headers: unknown): string | null {
  if (!headers || typeof headers !== "object") {
    return null;
  }
  if ("get" in headers && typeof headers.get === "function") {
    const value = headers.get("etag") ?? headers.get("ETag");
    if (typeof value === "string" && value.trim().length > 0) {
      return value.trim();
    }
  }
  for (const [key, value] of Object.entries(
    headers as Record<string, unknown>,
  )) {
    if (key.toLowerCase() === "etag" && typeof value === "string") {
      const trimmed = value.trim();
      if (trimmed.length > 0) return trimmed;
    }
  }
  return null;
}

function expectedPartSize(
  fileSize: number,
  partSize: number,
  partNumber: number,
  totalParts: number,
): number {
  if (partNumber < totalParts) {
    return partSize;
  }
  return fileSize - partSize * (totalParts - 1);
}

function isAbortError(error: unknown, signal?: AbortSignal): boolean {
  return Boolean(
    signal?.aborted ||
      axios.isCancel(error) ||
      (isApiError(error) && error.code === "UPLOAD_CANCELLED"),
  );
}

function createAbortError(): ApiError {
  return new ApiError({
    code: "UPLOAD_CANCELLED",
    message: "已暂停或取消上传",
    httpStatus: 0,
  });
}

function isExpiredOrMissingSessionError(error: unknown): boolean {
  if (!isApiError(error)) return false;
  return (
    error.code === API_CODES.FILE_UPLOAD_SESSION_NOT_FOUND ||
    error.code === API_CODES.FILE_UPLOAD_EXPIRED
  );
}

/** 创建管理端大文件分片直传客户端与并发断点续传引擎 */
export function createAdminMultipartUploadApi(
  client: HttpClient,
  apiOptions?: MultipartUploadApiOptions,
) {
  const init = (
    params: InitMultipartUploadParams,
    signal?: AbortSignal,
  ): Promise<InitMultipartUploadResult> => {
    return client.post<InitMultipartUploadResult>(
      "/admin/files/multipart/init",
      params,
      signal ? { signal } : undefined,
    );
  };

  const presignParts = (
    sessionId: string,
    partNumbers: number[],
    signal?: AbortSignal,
  ): Promise<PresignedPartItem[]> => {
    return client.post<PresignedPartItem[]>(
      `/admin/files/multipart/${sessionId}/parts/presign`,
      { partNumbers },
      signal ? { signal } : undefined,
    );
  };

  const listParts = (
    sessionId: string,
    signal?: AbortSignal,
  ): Promise<MultipartSessionParts> => {
    return client.get<MultipartSessionParts>(
      `/admin/files/multipart/${sessionId}/parts`,
      signal ? { signal } : undefined,
    );
  };

  const complete = (
    sessionId: string,
    parts: CompletedPartParam[],
  ): Promise<FileObject> => {
    return client.post<FileObject>(
      `/admin/files/multipart/${sessionId}/complete`,
      { parts },
    );
  };

  const abort = (sessionId: string): Promise<void> => {
    return client.delete<void>(`/admin/files/multipart/${sessionId}`);
  };

  const uploadMultipartFile = async (
    file: File,
    options?: MultipartUploadOptions,
  ): Promise<FileObject> => {
    const parentSignal = options?.signal;
    const runController = new AbortController();
    const runSignal = runController.signal;

    const onParentAbort = () => {
      runController.abort();
    };
    if (parentSignal) {
      if (parentSignal.aborted) {
        runController.abort();
      } else {
        parentSignal.addEventListener("abort", onParentAbort, { once: true });
      }
    }

    const assertNotAborted = () => {
      if (runSignal.aborted) {
        throw createAbortError();
      }
    };

    const concurrency = Math.max(
      1,
      options?.concurrency ?? DEFAULT_MULTIPART_CONCURRENCY,
    );
    const presignBatchSize = Math.min(
      100,
      Math.max(1, options?.presignBatchSize ?? DEFAULT_PRESIGN_BATCH_SIZE),
    );
    const maxPartRetries = Math.max(
      0,
      options?.maxPartRetries ?? DEFAULT_PART_MAX_RETRIES,
    );
    const partTimeoutMs = options?.partTimeoutMs ?? DEFAULT_PART_PUT_TIMEOUT_MS;

    try {
      assertNotAborted();

      // 若上一次合片请求超时或丢失响应且本地保存了完整分片清单，直接重试后端幂等 complete
      if (
        options?.resumeSessionId &&
        options.resumeCompletedParts &&
        options.resumeCompletedParts.length > 0
      ) {
        const resumeParts = options.resumeCompletedParts;
        options.onProgress?.({
          phase: "completing",
          sessionId: options.resumeSessionId,
          uploadedBytes: file.size,
          totalBytes: file.size,
          percent: 100,
          uploadedParts: resumeParts.length,
          totalParts: resumeParts.length,
          bytesPerSecond: 0,
          resumedParts: resumeParts.length,
        });
        try {
          return await complete(options.resumeSessionId, resumeParts);
        } catch (error) {
          if (isAbortError(error, runSignal)) throw createAbortError();
          if (!isExpiredOrMissingSessionError(error)) {
            throw error;
          }
        }
      }

      assertNotAborted();

      let session: InitMultipartUploadResult | null = null;
      const completedParts = new Map<number, string>();
      let resumedBytes = 0;

      if (options?.resumeSessionId) {
        try {
          const existing = await listParts(options.resumeSessionId, runSignal);
          const notExpired =
            Date.parse(existing.expiresAt) > Date.now() + 30_000;
          if (
            existing.status === "INITIATED" &&
            existing.originalName === file.name &&
            existing.fileSize === file.size &&
            notExpired
          ) {
            session = {
              sessionId: existing.sessionId,
              partSize: existing.partSize,
              totalParts: existing.totalParts,
              expiresAt: existing.expiresAt,
            };
            for (const part of existing.uploadedParts) {
              const expectedSize = expectedPartSize(
                existing.fileSize,
                existing.partSize,
                part.partNumber,
                existing.totalParts,
              );
              if (part.etag && part.size === expectedSize) {
                completedParts.set(part.partNumber, part.etag);
                resumedBytes += part.size;
              }
            }
          }
        } catch (error) {
          if (isAbortError(error, runSignal)) throw createAbortError();
          // 仅会话不存在或已过期才新建会话；FILE_INVALID_STATUS（如已合并待确认）须透传错误避免无故重传
          if (!isExpiredOrMissingSessionError(error)) {
            throw error;
          }
        }
      }

      assertNotAborted();

      if (!session) {
        const contentType = file.type.trim() || "application/octet-stream";
        const created = await init(
          {
            originalName: file.name,
            contentType,
            fileSize: file.size,
          },
          runSignal,
        );
        // 若 init 返回瞬间外层已取消，清理刚创建的远端会话且不再回调 onSessionReady
        if (runSignal.aborted) {
          void abort(created.sessionId).catch(() => {});
          throw createAbortError();
        }
        session = created;
      }

      options?.onSessionReady?.(session);

      const activeSession = session;
      const resumedParts = completedParts.size;
      const pendingPartNumbers: number[] = [];
      for (
        let partNumber = 1;
        partNumber <= activeSession.totalParts;
        partNumber++
      ) {
        if (!completedParts.has(partNumber)) {
          pendingPartNumbers.push(partNumber);
        }
      }

      const inFlightBytes = new Map<number, number>();
      let completedBytes = resumedBytes;
      const transferStartAt = Date.now();
      let lastSpeedSampleAt = transferStartAt;
      let lastSpeedSampleBytes = resumedBytes;
      let smoothedSpeed = 0;

      const emitProgress = (
        phase: MultipartUploadProgress["phase"],
        force = false,
      ) => {
        if (!options?.onProgress || runSignal.aborted) return;
        let activeBytes = 0;
        for (const loaded of inFlightBytes.values()) {
          activeBytes += loaded;
        }
        const uploadedBytes = Math.min(file.size, completedBytes + activeBytes);
        const now = Date.now();
        const elapsedMs = now - lastSpeedSampleAt;
        if (elapsedMs >= 500 || force) {
          const deltaBytes = Math.max(0, uploadedBytes - lastSpeedSampleBytes);
          const instantSpeed =
            elapsedMs > 0 ? (deltaBytes * 1000) / elapsedMs : smoothedSpeed;
          smoothedSpeed =
            smoothedSpeed === 0
              ? instantSpeed
              : smoothedSpeed * 0.65 + instantSpeed * 0.35;
          lastSpeedSampleAt = now;
          lastSpeedSampleBytes = uploadedBytes;
        }
        const percent =
          file.size > 0
            ? Math.min(100, Math.round((uploadedBytes * 100) / file.size))
            : 100;
        options.onProgress({
          phase,
          sessionId: activeSession.sessionId,
          uploadedBytes,
          totalBytes: file.size,
          percent,
          uploadedParts: completedParts.size,
          totalParts: activeSession.totalParts,
          bytesPerSecond: Math.max(0, Math.round(smoothedSpeed)),
          resumedParts,
        });
      };

      emitProgress("uploading", true);

      const uploadSinglePart = async (partItem: PresignedPartItem) => {
        const start = (partItem.partNumber - 1) * activeSession.partSize;
        const end = Math.min(file.size, start + activeSession.partSize);
        const chunk = file.slice(start, end);
        let currentPresigned = partItem;

        for (let attempt = 0; attempt <= maxPartRetries; attempt++) {
          assertNotAborted();
          inFlightBytes.set(partItem.partNumber, 0);
          try {
            const response = await axios.request({
              url: currentPresigned.uploadUrl,
              method: currentPresigned.method || "PUT",
              data: chunk,
              withCredentials: false,
              timeout: partTimeoutMs,
              signal: runSignal,
              onUploadProgress(event) {
                if (runSignal.aborted) return;
                inFlightBytes.set(
                  partItem.partNumber,
                  Math.min(chunk.size, event.loaded),
                );
                emitProgress("uploading");
              },
              ...(apiOptions?.putAdapter
                ? { adapter: apiOptions.putAdapter }
                : {}),
            });

            const etag = readEtagHeader(response.headers);
            if (!etag) {
              throw new ApiError({
                code: "STORAGE_ETAG_MISSING",
                message:
                  "对象存储未返回分片校验标识（ETag），请检查存储跨域配置",
                httpStatus: response.status,
              });
            }

            inFlightBytes.delete(partItem.partNumber);
            completedParts.set(partItem.partNumber, etag);
            completedBytes += chunk.size;
            emitProgress("uploading");
            return;
          } catch (error) {
            inFlightBytes.delete(partItem.partNumber);
            if (isAbortError(error, runSignal)) {
              throw createAbortError();
            }
            if (isApiError(error) && error.code === "STORAGE_ETAG_MISSING") {
              throw error;
            }
            if (attempt >= maxPartRetries) {
              const normalized = normalizeApiError(error);
              throw new ApiError({
                code: "STORAGE_UPLOAD_FAILED",
                message: `分片 #${partItem.partNumber} 上传失败，可点击继续上传进行断点续传`,
                httpStatus: normalized.httpStatus,
              });
            }
            // 若当前分片预签名即将过期，重试前重新向服务端申请预签名链接
            if (Date.parse(currentPresigned.expiresAt) <= Date.now() + 60_000) {
              const refreshed = await presignParts(
                activeSession.sessionId,
                [partItem.partNumber],
                runSignal,
              );
              if (refreshed[0]) {
                currentPresigned = refreshed[0];
              }
            }
          }
        }
      };

      for (
        let offset = 0;
        offset < pendingPartNumbers.length;
        offset += presignBatchSize
      ) {
        assertNotAborted();
        const batchNumbers = pendingPartNumbers.slice(
          offset,
          offset + presignBatchSize,
        );
        const presignedBatch = await presignParts(
          activeSession.sessionId,
          batchNumbers,
          runSignal,
        );
        let cursor = 0;
        let firstError: unknown = null;
        const workerCount = Math.min(concurrency, presignedBatch.length);
        const workers = Array.from({ length: workerCount }, async () => {
          while (!runSignal.aborted && cursor < presignedBatch.length) {
            const nextIndex = cursor;
            cursor += 1;
            const item = presignedBatch[nextIndex];
            if (!item) continue;
            try {
              await uploadSinglePart(item);
            } catch (error) {
              if (!firstError) {
                firstError = error;
              }
              runController.abort();
              return;
            }
          }
        });
        await Promise.allSettled(workers);
        if (firstError) {
          throw firstError;
        }
      }

      assertNotAborted();

      const sortedParts: CompletedPartParam[] = Array.from(
        completedParts.entries(),
      )
        .sort(([left], [right]) => left - right)
        .map(([partNumber, etag]) => ({ partNumber, etag }));

      emitProgress("completing", true);
      options?.onBeforeComplete?.({
        sessionId: activeSession.sessionId,
        parts: sortedParts,
      });

      return await complete(activeSession.sessionId, sortedParts);
    } catch (error) {
      if (parentSignal?.aborted) {
        throw createAbortError();
      }
      throw error;
    } finally {
      parentSignal?.removeEventListener("abort", onParentAbort);
    }
  };

  return {
    init,
    presignParts,
    listParts,
    complete,
    abort,
    uploadMultipartFile,
  };
}
