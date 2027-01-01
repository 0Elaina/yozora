import {
  DANMAKU_CONTENT_MAX_LENGTH,
  DANMAKU_DEFAULT_COLOR,
  DANMAKU_HEX_COLOR_PATTERN,
  type DanmakuMode,
  type PublicDanmakuItem,
} from "@yozora/shared";
import type { Danmu, Mode } from "artplayer-plugin-danmuku";

const AUTO_NEXT_STORAGE_KEY = "yozora-web-auto-next";

export const ARTPLAYER_DANMAKU_COLORS: string[] = [
  "#FFFFFF",
  "#FE0302",
  "#FF7204",
  "#FFAA02",
  "#FFD302",
  "#FFFF00",
  "#A0EE00",
  "#00CD00",
  "#019899",
  "#4266BE",
  "#89D5FF",
  "#CC0273",
];

/** 业务弹幕模式转 ArtPlayer 插件模式枚举（0=滚动，1=顶部，2=底部） */
export function danmakuModeToArtMode(mode: DanmakuMode): Mode {
  if (mode === "TOP") return 1;
  if (mode === "BOTTOM") return 2;
  return 0;
}

/** ArtPlayer 插件模式枚举转业务弹幕模式 */
export function artModeToDanmakuMode(mode: number | undefined): DanmakuMode {
  if (mode === 1) return "TOP";
  if (mode === 2) return "BOTTOM";
  return "SCROLL";
}

/** 将服务端弹幕条目转换为 ArtPlayer 渲染项（本人弹幕带描边高亮；0 时刻映射为 0.001s 避开插件假值回退） */
export function toArtDanmu(item: PublicDanmakuItem): Danmu {
  return {
    text: item.content,
    time: item.timeMs > 0 ? item.timeMs / 1000 : 0.001,
    mode: danmakuModeToArtMode(item.mode),
    color: item.color,
    border: item.mine,
  };
}

/** 校验并清洗弹幕正文（拒绝空内容、超长与非法控制字符） */
export function validateDanmakuText(
  raw: string,
): { ok: true; text: string } | { ok: false; message: string } {
  const trimmed = raw.trim();
  if (!trimmed) {
    return { ok: false, message: "请输入弹幕内容" };
  }
  for (let i = 0; i < trimmed.length; i++) {
    const code = trimmed.charCodeAt(i);
    if (code < 0x20 || code === 0x7f) {
      return { ok: false, message: "弹幕内容不能包含换行或控制字符" };
    }
  }
  if (trimmed.length > DANMAKU_CONTENT_MAX_LENGTH) {
    return {
      ok: false,
      message: `弹幕长度不能超过 ${DANMAKU_CONTENT_MAX_LENGTH} 字`,
    };
  }
  return { ok: true, text: trimmed };
}

/** 规范化弹幕十六进制颜色值 */
export function normalizeDanmakuColor(raw: string | undefined): string {
  if (!raw) return DANMAKU_DEFAULT_COLOR;
  const trimmed = raw.trim().toUpperCase();
  return DANMAKU_HEX_COLOR_PATTERN.test(trimmed)
    ? trimmed
    : DANMAKU_DEFAULT_COLOR;
}

/** 按时间轴与 ID 升序插入新发送的弹幕，保持列表与服务端顺序一致 */
export function insertDanmakuSorted(
  list: readonly PublicDanmakuItem[],
  item: PublicDanmakuItem,
): PublicDanmakuItem[] {
  const filtered = list.filter((existing) => existing.id !== item.id);
  const next = [...filtered, item];
  next.sort((a, b) => {
    if (a.timeMs !== b.timeMs) return a.timeMs - b.timeMs;
    if (a.id.length !== b.id.length) return a.id.length - b.id.length;
    return a.id < b.id ? -1 : a.id > b.id ? 1 : 0;
  });
  return next;
}

/** 读取自动连播下一集偏好（默认开启） */
export function readAutoNextPreference(): boolean {
  if (typeof window === "undefined") return true;
  try {
    const raw = window.localStorage.getItem(AUTO_NEXT_STORAGE_KEY);
    if (raw === "false") return false;
  } catch {
    // 忽略无痕模式存储受限
  }
  return true;
}

/** 持久化自动连播下一集偏好 */
export function writeAutoNextPreference(enabled: boolean): void {
  if (typeof window === "undefined") return;
  try {
    window.localStorage.setItem(AUTO_NEXT_STORAGE_KEY, String(enabled));
  } catch {
    // 忽略无痕模式存储受限
  }
}
