package com.nep.yozora.user.mapper;

import java.time.OffsetDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.common.core.response.DailyCountItem;
import com.nep.yozora.user.model.dto.UserStatsSummary;
import com.nep.yozora.user.model.entity.UserAccount;

@Mapper
public interface UserAccountMapper extends BaseMapper<UserAccount> {

    /**
     * 聚合统计普通用户总量、各状态数量及今日/统计窗口内新增人数
     */
    UserStatsSummary selectUserStatsSummary(
            @Param("todayStart") OffsetDateTime todayStart,
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);

    /**
     * 按 UTC 自然日统计窗口内每日普通用户新增注册人数
     */
    List<DailyCountItem> selectDailyRegistrations(
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);
}
