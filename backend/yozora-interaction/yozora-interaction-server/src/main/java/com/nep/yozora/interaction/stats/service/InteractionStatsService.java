package com.nep.yozora.interaction.stats.service;

import com.nep.yozora.interaction.stats.model.vo.InteractionStatsVO;

/**
 * 管理端社区互动概览统计服务
 */
public interface InteractionStatsService {

    InteractionStatsVO getInteractionStats(int days);
}
