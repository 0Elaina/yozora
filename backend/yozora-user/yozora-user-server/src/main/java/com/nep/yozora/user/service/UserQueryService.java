package com.nep.yozora.user.service;

import java.util.List;

import com.nep.yozora.user.api.model.dto.UserSummaryDTO;

public interface UserQueryService {
    /**
     * 根据用户 ID 查询内部用户摘要信息
     *
     * @param userId 用户 ID
     * @return 用户摘要信息
     */
    UserSummaryDTO getInternalUser(Long userId);

    /**
     * 批量查询内部用户摘要信息
     *
     * @param userIds 用户 ID 列表
     * @return 用户摘要信息列表
     */
    List<UserSummaryDTO> batchGetInternalUsers(List<Long> userIds);
}
