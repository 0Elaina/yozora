package com.nep.yozora.anime.sync.provider.model;

import java.util.List;

/**
 * 外部数据源分集分页拉取结果（始终从第 0 条开始完整分页拉取，complete=true 表示已触达外部列表末尾）
 */
public record ExternalEpisodePage(
        List<ExternalEpisodeDetail> episodes,
        int rawTotal,
        boolean complete) {

    public static ExternalEpisodePage empty() {
        return new ExternalEpisodePage(List.of(), 0, false);
    }
}
