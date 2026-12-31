import type { CompletedPartParam } from "@yozora/shared";

const STORAGE_KEY = "yozora:admin:multipart-upload-sessions";
const EXPIRY_BUFFER_MS = 30_000;

export interface SavedUploadSession {
  sessionId: string;
  expiresAt: string;
  /** 若合片阶段丢响应，保留完整分片清单以便直接重试幂等 complete */
  completedParts?: CompletedPartParam[];
}

type StoredSessionMap = Record<string, SavedUploadSession>;

function buildFingerprintKey(
  accountId: string,
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): string {
  return `${accountId}:${episodeId}:${file.name}:${file.size}:${file.lastModified}`;
}

function parseCompletedParts(raw: unknown): CompletedPartParam[] | undefined {
  if (!Array.isArray(raw) || raw.length === 0) return undefined;
  const parts: CompletedPartParam[] = [];
  for (const item of raw) {
    if (
      item &&
      typeof item === "object" &&
      "partNumber" in item &&
      "etag" in item &&
      typeof item.partNumber === "number" &&
      typeof item.etag === "string" &&
      item.partNumber > 0 &&
      item.etag.trim().length > 0
    ) {
      parts.push({ partNumber: item.partNumber, etag: item.etag });
    } else {
      return undefined;
    }
  }
  return parts;
}

function readAllSessions(): StoredSessionMap {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return {};
    const parsed = JSON.parse(raw) as unknown;
    if (!parsed || typeof parsed !== "object") return {};
    const now = Date.now();
    const valid: StoredSessionMap = {};
    for (const [key, item] of Object.entries(
      parsed as Record<string, unknown>,
    )) {
      if (
        item &&
        typeof item === "object" &&
        "sessionId" in item &&
        "expiresAt" in item &&
        typeof item.sessionId === "string" &&
        typeof item.expiresAt === "string" &&
        Date.parse(item.expiresAt) > now + EXPIRY_BUFFER_MS
      ) {
        const completedParts =
          "completedParts" in item
            ? parseCompletedParts(item.completedParts)
            : undefined;
        valid[key] = {
          sessionId: item.sessionId,
          expiresAt: item.expiresAt,
          ...(completedParts ? { completedParts } : {}),
        };
      }
    }
    return valid;
  } catch {
    return {};
  }
}

function writeAllSessions(map: StoredSessionMap): void {
  try {
    if (Object.keys(map).length === 0) {
      window.localStorage.removeItem(STORAGE_KEY);
    } else {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(map));
    }
  } catch {
    // 忽略无痕模式或存储配额异常，回退为单次上传
  }
}

/** 读取指定管理员、分集与本地文件指纹对应的活跃分片会话 */
export function getSavedUploadSession(
  accountId: string | null | undefined,
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): SavedUploadSession | null {
  if (!accountId) return null;
  const all = readAllSessions();
  return all[buildFingerprintKey(accountId, episodeId, file)] ?? null;
}

/** 按管理员归属持久化活跃分片会话，便于刷新或失败后重选同一文件自动断点续传 */
export function saveUploadSession(
  accountId: string | null | undefined,
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
  session: SavedUploadSession,
): void {
  if (!accountId) return;
  const all = readAllSessions();
  all[buildFingerprintKey(accountId, episodeId, file)] = session;
  writeAllSessions(all);
}

/** 清理指定管理员、分集与文件指纹对应的断点续传记录 */
export function clearSavedUploadSession(
  accountId: string | null | undefined,
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): void {
  if (!accountId) return;
  const all = readAllSessions();
  delete all[buildFingerprintKey(accountId, episodeId, file)];
  writeAllSessions(all);
}
