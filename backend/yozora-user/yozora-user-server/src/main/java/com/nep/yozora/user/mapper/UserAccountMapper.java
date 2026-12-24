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
     * 聚合统计普通用户总量与各状态数量
     */
    UserStatsSummary selectUserStatsSummary();

    /**
     * 按 UTC 自然日统计窗口内每日普通用户新增注册人数
     */
    List<DailyCountItem> selectDailyRegistrations(
            @Param("rangeStart") OffsetDateTime rangeStart,
            @Param("rangeEnd") OffsetDateTime rangeEnd);

    /**
     * 行锁查询指定用户账号（用于头像替换/移除并发序列化与旧头像精确回收）
     *
     * @param userId 用户账号 ID
     * @return 用户账号实体（不存在时返回 null）
     */
    UserAccount selectByIdForUpdate(@Param("userId") Long userId);
}
