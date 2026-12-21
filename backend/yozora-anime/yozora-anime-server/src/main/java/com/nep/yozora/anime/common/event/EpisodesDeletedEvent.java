package com.nep.yozora.anime.common.event;

import java.util.List;

/**
 * 分集逻辑删除本地应用事件（同事务通知下游清理外部映射）
 */
public record EpisodesDeletedEvent(List<Long> episodeIds) {
}
