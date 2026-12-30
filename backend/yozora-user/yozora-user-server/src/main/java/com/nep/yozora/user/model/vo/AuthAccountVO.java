package com.nep.yozora.user.model.vo;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.api.model.enums.RoleCode;
import com.nep.yozora.user.model.entity.UserAccount;

import lombok.Builder;

/**
 * 登录与刷新响应中的账号基础摘要视图
 */
@Builder
public record AuthAccountVO(
        String id,
        AccountType accountType,
        String username,
        String email,
        String nickname,
        String avatarUrl,
        RoleCode role,
        boolean hasPassword) {

    public static AuthAccountVO of(UserAccount account, String avatarUrl) {
        return builder()
                .id(String.valueOf(account.getId()))
                .accountType(account.getAccountType())
                .username(account.getUsername())
                .email(account.getEmail())
                .nickname(account.getNickname())
                .avatarUrl(avatarUrl)
                .role(account.getRole())
                .hasPassword(account.hasPassword())
                .build();
    }
}
