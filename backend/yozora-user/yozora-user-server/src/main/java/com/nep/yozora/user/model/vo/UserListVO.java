package com.nep.yozora.user.model.vo;

import java.time.OffsetDateTime;

import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.model.entity.UserAccount;

import lombok.Builder;

/**
 * 管理端普通用户列表视图
 */
@Builder
public record UserListVO(
        String id,
        String username,
        String email,
        String nickname,
        String avatarUrl,
        AccountStatus status,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt) {

    public static UserListVO of(UserAccount account, String avatarUrl) {
        return builder()
                .id(String.valueOf(account.getId()))
                .username(account.getUsername())
                .email(account.getEmail())
                .nickname(account.getNickname())
                .avatarUrl(avatarUrl)
                .status(account.getStatus())
                .lastLoginAt(account.getLastLoginAt())
                .createdAt(account.getCreatedAt())
                .build();
    }
}
