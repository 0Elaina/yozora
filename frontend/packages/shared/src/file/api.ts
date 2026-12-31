import axios, { type AxiosAdapter } from "axios";
import type { AccountType } from "../auth/store";
import { ApiError, normalizeApiError } from "../core/errors";
import type { HttpClient } from "../core/http";

export type FileVisibility = "PUBLIC" | "PRIVATE";
export type FileCategory = "IMAGE" | "VIDEO";
export type FileStatus = "AVAILABLE" | "DELETED";

export const ALLOWED_IMAGE_MIME_TYPES = [
  "image/jpeg",
  "image/png",
  "image/webp",
] as const;

export const IMAGE_FILE_ACCEPT = "image/jpeg,image/png,image/webp";

export const USER_UPLOAD_MAX_BYTES = 5 * 1024 * 1024;
export const ADMIN_UPLOAD_MAX_BYTES = 10 * 1024 * 1024;
export const DEFAULT_STORAGE_PUT_TIMEOUT_MS = 60_000;

export interface PresignUploadParams {
  originalName: string;
  contentType: string;
  fileSize: number;
  visibility?: FileVisibility;
}

export interface PresignUploadResult {
  fileId: string;
  uploadUrl: string;
  method: string;
  headers: Record<string, string>;
  expiresAt: string;
}

export interface FileObject {
  id: string;
  category: FileCategory;
  visibility: FileVisibility;
  objectKey: string;
  url: string | null;
  originalName: string;
  contentType: string;
  fileSize: number;
  status: FileStatus;
  uploaderId: string;
  uploaderType: AccountType;
  boundAt: string | null;
  createdAt: string;
}

export interface UploadFileOptions {
  visibility?: FileVisibility;
  onProgress?: (percent: number) => void;
  signal?: AbortSignal;
  timeoutMs?: number;
}

export interface FileUploadApiOptions {
  /** 测试专用直传适配器 */
  putAdapter?: AxiosAdapter;
}

export function normalizeImageContentType(contentType: string): string {
  const lowered = contentType.trim().toLowerCase();
  return lowered === "image/jpg" ? "image/jpeg" : lowered;
}

/** 格式化文件字节体积为人类可读文本 */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  if (bytes < 1024 * 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }
  return `${(bytes / (1024 * 1024 * 1024)).toFixed(2)} GB`;
}

/** 前置校验图片文件的 MIME 类型与体积限制，合规返回 null，否则返回错误提示 */
export function validateImageFile(
  file: Pick<File, "type" | "size">,
  maxSizeBytes: number,
): string | null {
  const normalizedType = normalizeImageContentType(file.type);
  if (
    !ALLOWED_IMAGE_MIME_TYPES.includes(
      normalizedType as (typeof ALLOWED_IMAGE_MIME_TYPES)[number],
    )
  ) {
    return "仅支持 JPG、PNG、WebP 格式图片";
  }
  if (file.size <= 0) {
    return "文件内容为空，请重新选择";
  }
  if (file.size > maxSizeBytes) {
    return `图片大小不能超过 ${formatFileSize(maxSizeBytes)}`;
  }
  return null;
}

/** 创建跨端通用的单文件预签名直传客户端（C 端传 /files，管理端传 /admin/files） */
export function createFileUploadApi(
  client: HttpClient,
  basePath: "/files" | "/admin/files",
  apiOptions?: FileUploadApiOptions,
) {
  const presign = (
    params: PresignUploadParams,
  ): Promise<PresignUploadResult> => {
    return client.post<PresignUploadResult>(
      `${basePath}/uploads/presign`,
      params,
    );
  };

  const complete = (fileId: string): Promise<FileObject> => {
    return client.post<FileObject>(`${basePath}/uploads/${fileId}/complete`);
  };

  const uploadFile = async (
    file: File,
    options?: UploadFileOptions,
  ): Promise<FileObject> => {
    const throwIfAborted = () => {
      if (options?.signal?.aborted) {
        throw new ApiError({
          code: "UPLOAD_CANCELLED",
          message: "已取消上传",
          httpStatus: 0,
        });
      }
    };

    throwIfAborted();
    const contentType = normalizeImageContentType(
      file.type || "application/octet-stream",
    );
    const presigned = await presign({
      originalName: file.name,
      contentType,
      fileSize: file.size,
      visibility: options?.visibility ?? "PUBLIC",
    });

    throwIfAborted();
    try {
      await axios.request({
        url: presigned.uploadUrl,
        method: presigned.method || "PUT",
        data: file,
        headers: presigned.headers,
        withCredentials: false,
        timeout: options?.timeoutMs ?? DEFAULT_STORAGE_PUT_TIMEOUT_MS,
        signal: options?.signal,
        onUploadProgress(event) {
          if (!options?.onProgress) return;
          const total = event.total ?? file.size;
          if (total > 0) {
            options.onProgress(
              Math.min(100, Math.round((event.loaded * 100) / total)),
            );
          }
        },
        ...(apiOptions?.putAdapter ? { adapter: apiOptions.putAdapter } : {}),
      });
    } catch (error) {
      if (axios.isCancel(error) || options?.signal?.aborted) {
        throw new ApiError({
          code: "UPLOAD_CANCELLED",
          message: "已取消上传",
          httpStatus: 0,
        });
      }
      const normalized = normalizeApiError(error);
      throw new ApiError({
        code: "STORAGE_UPLOAD_FAILED",
        message: "文件上传至存储服务失败，请重试",
        httpStatus: normalized.httpStatus,
      });
    }

    throwIfAborted();
    options?.onProgress?.(100);
    return complete(presigned.fileId);
  };

  return {
    presign,
    complete,
    uploadFile,
  };
}
