package com.nep.yozora.user.service;

import com.nep.yozora.user.model.vo.UserStatsVO;

/**
 * 管理端普通用户概览统计服务
 */
public interface UserStatsService {

    UserStatsVO getUserStats(int days);
}
