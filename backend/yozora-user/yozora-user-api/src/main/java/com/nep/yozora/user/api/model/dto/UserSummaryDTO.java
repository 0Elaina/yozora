package com.nep.yozora.user.api.model.dto;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.api.model.enums.AccountStatus;

import lombok.Builder;

/**
 * 跨服务内部用户基础摘要 DTO
 */
@Builder
public record UserSummaryDTO(
        Long id,
        AccountType accountType,
        String username,
        String nickname,
        String avatarUrl,
        AccountStatus status) {

    public boolean isActive() {
        return status == AccountStatus.ACTIVE;
    }

    public boolean isUserAccount() {
        return accountType == AccountType.USER;
    }
}
