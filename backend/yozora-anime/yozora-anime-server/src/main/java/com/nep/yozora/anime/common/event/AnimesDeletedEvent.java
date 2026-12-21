package com.nep.yozora.anime.common.event;

import java.util.List;

/**
 * 番剧逻辑删除本地应用事件（同事务通知下游清理外部映射）
 */
public record AnimesDeletedEvent(List<Long> animeIds) {
}
