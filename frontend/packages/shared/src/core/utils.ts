import dayjs from "dayjs";

const AUTH_ROUTE_PREFIXES = ["/login", "/register"];

/** 将后端 UTC ISO 时间格式化为本地展示时间 */
export function formatDateTime(
  value: string | null | undefined,
  pattern = "YYYY-MM-DD HH:mm",
): string {
  if (!value) return "-";
  const parsed = dayjs(value);
  return parsed.isValid() ? parsed.format(pattern) : "-";
}

/** 格式化日期部分 */
export function formatDate(value: string | null | undefined): string {
  return formatDateTime(value, "YYYY-MM-DD");
}

/** 将秒数格式化为播放时长文本（MM:SS 或 H:MM:SS） */
export function formatDuration(seconds: number | null | undefined): string {
  if (seconds === null || seconds === undefined || !Number.isFinite(seconds)) {
    return "-";
  }
  const total = Math.max(0, Math.floor(seconds));
  const hours = Math.floor(total / 3600);
  const minutes = Math.floor((total % 3600) / 60);
  const secs = total % 60;
  const mm = String(minutes).padStart(2, "0");
  const ss = String(secs).padStart(2, "0");
  return hours > 0 ? `${hours}:${mm}:${ss}` : `${mm}:${ss}`;
}

/** 校验并清洗站内回跳路径，防止开放重定向与登录页循环跳转 */
export function sanitizeRedirectPath(
  raw: string | null | undefined,
  fallback = "/",
): string {
  if (!raw) return fallback;
  const trimmed = raw.trim();
  if (
    !trimmed.startsWith("/") ||
    trimmed.startsWith("//") ||
    trimmed.startsWith("/\\") ||
    /[\r\n\t]/.test(trimmed)
  ) {
    return fallback;
  }

  const pathOnly = trimmed.split(/[?#]/, 1)[0] ?? trimmed;
  if (
    AUTH_ROUTE_PREFIXES.some(
      (prefix) => pathOnly === prefix || pathOnly.startsWith(`${prefix}/`),
    )
  ) {
    return fallback;
  }

  return trimmed;
}

/** 提取头像缺省首字（中文取首字，拉丁字母取大写前 1-2 位） */
export function getAvatarFallback(name: string | null | undefined): string {
  const trimmed = name?.trim();
  if (!trimmed) return "Y";
  const first = trimmed.charAt(0);
  if (/^[A-Za-z0-9]$/.test(first)) {
    return trimmed.slice(0, 2).toUpperCase();
  }
  return first;
}
