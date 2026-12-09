package com.nep.yozora.user.api.model.enums;

import java.util.List;

/**
 * 账号状态枚举
 */
public enum AccountStatus {
    ACTIVE,
    BANNED,
    DISABLED;

    public static final List<AccountStatus> userStatusList = List.of(
            ACTIVE, BANNED);

    public boolean isUserStatus() {
        return userStatusList.contains(this);
    }
}
