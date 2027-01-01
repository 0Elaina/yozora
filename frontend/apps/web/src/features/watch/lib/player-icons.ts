/** 构建与 Yozora 全站一致的 Lucide 纤细圆角线性 SVG 图标 */
function lucideSvg(inner: string, size = 20): string {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round">${inner}</svg>`;
}

/** 极简无外框的中央播放三角图标（尺寸匹配 ArtPlayer 内置 scale(3) 缩放体系） */
const MINIMAL_CENTER_PLAY = `<svg xmlns="http://www.w3.org/2000/svg" width="20" height="20" viewBox="0 0 24 24" fill="currentColor" stroke="none"><path d="M6.5 4.8a1.8 1.8 0 0 1 2.71-1.55l11.2 6.6a1.8 1.8 0 0 1 0 3.1l-11.2 6.6A1.8 1.8 0 0 1 6.5 18V4.8Z"/></svg>`;

/** ArtPlayer 播控与设置菜单自定义 Lucide 图标集 */
export const YOZORA_PLAYER_ICONS: Record<string, string> = {
  state: MINIMAL_CENTER_PLAY,
  play: lucideSvg(
    '<path d="M5 5a2 2 0 0 1 3.008-1.728l11.997 6.998a2 2 0 0 1 .003 3.458l-12 7A2 2 0 0 1 5 19z" fill="currentColor"/>',
    19,
  ),
  pause: lucideSvg(
    '<rect x="14" y="4" width="4" height="16" rx="1.2" fill="currentColor"/><rect x="6" y="4" width="4" height="16" rx="1.2" fill="currentColor"/>',
    19,
  ),
  volume: lucideSvg(
    '<path d="M11 4.702a.705.705 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.705.705 0 0 0 11 19.298z"/><path d="M16 9a5 5 0 0 1 0 6"/><path d="M19.364 18.364a9 9 0 0 0 0-12.728"/>',
    20,
  ),
  volumeClose: lucideSvg(
    '<path d="M11 4.702a.7.7 0 0 0-1.203-.498L6.413 7.587A1.4 1.4 0 0 1 5.416 8H3a1 1 0 0 0-1 1v6a1 1 0 0 0 1 1h2.416a1.4 1.4 0 0 1 .997.413l3.383 3.384A.7.7 0 0 0 11 19.298z"/><path d="m16.5 14.5 5-5"/><path d="m16.5 9.5 5 5"/>',
    20,
  ),
  setting: lucideSvg(
    '<path d="M9.671 4.136a2.34 2.34 0 0 1 4.659 0 2.34 2.34 0 0 0 3.319 1.915 2.34 2.34 0 0 1 2.33 4.033 2.34 2.34 0 0 0 0 3.831 2.34 2.34 0 0 1-2.33 4.033 2.34 2.34 0 0 0-3.319 1.915 2.34 2.34 0 0 1-4.659 0 2.34 2.34 0 0 0-3.32-1.915 2.34 2.34 0 0 1-2.33-4.033 2.34 2.34 0 0 0 0-3.831A2.34 2.34 0 0 1 6.35 6.051a2.34 2.34 0 0 0 3.319-1.915"/><circle cx="12" cy="12" r="3"/>',
    19,
  ),
  pip: lucideSvg(
    '<path d="M21 9V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v10c0 1.1.9 2 2 2h4"/><rect width="10" height="7" x="12" y="13" rx="2"/>',
    19,
  ),
  fullscreenWebOn: lucideSvg(
    '<path d="M15 3h6v6"/><path d="m21 3-7 7"/><path d="m3 21 7-7"/><path d="M9 21H3v-6"/>',
    18,
  ),
  fullscreenWebOff: lucideSvg(
    '<path d="m14 10 7-7"/><path d="M20 10h-6V4"/><path d="m3 21 7-7"/><path d="M4 14h6v6"/>',
    18,
  ),
  fullscreenOn: lucideSvg(
    '<path d="M8 3H5a2 2 0 0 0-2 2v3"/><path d="M21 8V5a2 2 0 0 0-2-2h-3"/><path d="M3 16v3a2 2 0 0 0 2 2h3"/><path d="M16 21h3a2 2 0 0 0 2-2v-3"/>',
    19,
  ),
  fullscreenOff: lucideSvg(
    '<path d="M8 3v3a2 2 0 0 1-2 2H3"/><path d="M21 8h-3a2 2 0 0 1-2-2V3"/><path d="M3 16h3a2 2 0 0 1 2 2v3"/><path d="M16 21v-3a2 2 0 0 1 2-2h3"/>',
    19,
  ),
  playbackRate: lucideSvg(
    '<path d="m12 14 4-4"/><path d="M3.34 19a10 10 0 1 1 17.32 0"/>',
    17,
  ),
  aspectRatio: lucideSvg(
    '<rect width="12" height="20" x="6" y="2" rx="2"/><rect width="20" height="12" x="2" y="6" rx="2"/>',
    17,
  ),
  check: lucideSvg('<path d="M20 6 9 17l-5-5"/>', 16),
  arrowLeft: lucideSvg('<path d="m15 18-6-6 6-6"/>', 16),
  arrowRight: lucideSvg('<path d="m9 18 6-6-6-6"/>', 16),
};
