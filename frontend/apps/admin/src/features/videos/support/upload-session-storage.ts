const STORAGE_KEY = "yozora:admin:multipart-upload-sessions";
const EXPIRY_BUFFER_MS = 30_000;

export interface SavedUploadSession {
  sessionId: string;
  expiresAt: string;
}

type StoredSessionMap = Record<string, SavedUploadSession>;

function buildFingerprintKey(
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): string {
  return `${episodeId}:${file.name}:${file.size}:${file.lastModified}`;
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
        valid[key] = {
          sessionId: item.sessionId,
          expiresAt: item.expiresAt,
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

/** 读取指定分集与本地文件指纹对应的活跃分片会话 */
export function getSavedUploadSession(
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): SavedUploadSession | null {
  const all = readAllSessions();
  return all[buildFingerprintKey(episodeId, file)] ?? null;
}

/** 持久化活跃分片会话，便于刷新或失败后重选同一文件自动断点续传 */
export function saveUploadSession(
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
  session: SavedUploadSession,
): void {
  const all = readAllSessions();
  all[buildFingerprintKey(episodeId, file)] = session;
  writeAllSessions(all);
}

/** 清理指定分集与文件指纹对应的断点续传记录 */
export function clearSavedUploadSession(
  episodeId: string,
  file: Pick<File, "name" | "size" | "lastModified">,
): void {
  const all = readAllSessions();
  delete all[buildFingerprintKey(episodeId, file)];
  writeAllSessions(all);
}
