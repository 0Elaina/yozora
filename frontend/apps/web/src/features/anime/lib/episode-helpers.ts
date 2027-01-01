import {
  type AnimeLastWatchedSnapshot,
  EPISODE_TYPE_LABELS,
  EPISODE_TYPES,
  type EpisodeType,
  type EpisodeWatchProgress,
  type PublicEpisodeItem,
} from "@yozora/shared";

export interface EpisodeTypeGroup {
  type: EpisodeType;
  label: string;
  items: PublicEpisodeItem[];
}

export interface PrimaryPlayAction {
  episode: PublicEpisodeItem;
  mode: "resume" | "start";
  progress: AnimeLastWatchedSnapshot | null;
}

export interface AdjacentPlayableEpisodes {
  prev: PublicEpisodeItem | null;
  next: PublicEpisodeItem | null;
}

const RESUME_TAIL_THRESHOLD_SECONDS = 5;

/** 按正片 / 特别篇 / 预告顺序将分集分组，仅保留非空分组 */
export function groupEpisodesByType(
  episodes: readonly PublicEpisodeItem[],
): EpisodeTypeGroup[] {
  const buckets = new Map<EpisodeType, PublicEpisodeItem[]>();
  for (const episode of episodes) {
    const list = buckets.get(episode.episodeType);
    if (list) {
      list.push(episode);
    } else {
      buckets.set(episode.episodeType, [episode]);
    }
  }

  return EPISODE_TYPES.flatMap((type) => {
    const items = buckets.get(type);
    if (!items || items.length === 0) return [];
    return [{ type, label: EPISODE_TYPE_LABELS[type], items }];
  });
}

/** 格式化分集编号短标签 */
export function formatEpisodeLabel(
  episode: Pick<PublicEpisodeItem, "episodeType" | "episodeNumber">,
): string {
  const num = episode.episodeNumber.trim();
  if (episode.episodeType === "MAIN") {
    return /^\d+(\.\d+)?$/.test(num) ? `第 ${num} 集` : num;
  }
  if (episode.episodeType === "SP") {
    return /^(sp|ova|oad)/i.test(num) ? num : `SP ${num}`;
  }
  return /^pv/i.test(num) ? num : `PV ${num}`;
}

/** 解析番剧详情页主播放按钮的目标分集（优先续播上次观看的可播分集） */
export function resolvePrimaryEpisode(
  episodes: readonly PublicEpisodeItem[],
  lastWatched: AnimeLastWatchedSnapshot | null | undefined,
): PrimaryPlayAction | null {
  if (lastWatched) {
    const matched = episodes.find(
      (item) => item.id === lastWatched.episodeId && item.playable,
    );
    if (matched) {
      return {
        episode: matched,
        mode: "resume",
        progress: lastWatched,
      };
    }
  }

  for (const type of EPISODE_TYPES) {
    const firstPlayable = episodes.find(
      (item) => item.episodeType === type && item.playable,
    );
    if (firstPlayable) {
      return {
        episode: firstPlayable,
        mode: "start",
        progress: null,
      };
    }
  }

  return null;
}

/** 在当前分集所属类型分组内查找相邻的可播上一集与下一集 */
export function findAdjacentPlayableEpisodes(
  episodes: readonly PublicEpisodeItem[],
  currentEpisodeId: string,
): AdjacentPlayableEpisodes {
  const current = episodes.find((item) => item.id === currentEpisodeId);
  if (!current) {
    return { prev: null, next: null };
  }

  const sameGroup = episodes.filter(
    (item) => item.episodeType === current.episodeType,
  );
  const currentIndex = sameGroup.findIndex(
    (item) => item.id === currentEpisodeId,
  );
  if (currentIndex < 0) {
    return { prev: null, next: null };
  }

  let prev: PublicEpisodeItem | null = null;
  for (let i = currentIndex - 1; i >= 0; i--) {
    const candidate = sameGroup[i];
    if (candidate?.playable) {
      prev = candidate;
      break;
    }
  }

  let next: PublicEpisodeItem | null = null;
  for (let i = currentIndex + 1; i < sameGroup.length; i++) {
    const candidate = sameGroup[i];
    if (candidate?.playable) {
      next = candidate;
      break;
    }
  }

  return { prev, next };
}

/** 计算单集观看进度百分比（0~100） */
export function computeProgressPercent(
  progressSeconds: number,
  durationSeconds: number,
): number {
  if (durationSeconds <= 0 || progressSeconds <= 0) return 0;
  return Math.min(
    100,
    Math.max(0, Math.round((progressSeconds / durationSeconds) * 100)),
  );
}

/** 判断进入播放页时是否应自动定位至上次观看断点（片尾最后 5 秒内改为从头播） */
export function shouldAutoResume(
  progress:
    | Pick<EpisodeWatchProgress, "progressSeconds" | "durationSeconds">
    | null
    | undefined,
): boolean {
  if (!progress || progress.progressSeconds <= 0) return false;
  if (progress.durationSeconds <= 0) return true;
  return (
    progress.durationSeconds - progress.progressSeconds >
    RESUME_TAIL_THRESHOLD_SECONDS
  );
}

/** 按 episodeId 建立单番剧各分集观看进度索引 */
export function buildProgressMap(
  items: readonly EpisodeWatchProgress[] | undefined,
): Map<string, EpisodeWatchProgress> {
  const map = new Map<string, EpisodeWatchProgress>();
  if (!items) return map;
  for (const item of items) {
    map.set(item.episodeId, item);
  }
  return map;
}
