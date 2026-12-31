package com.nep.yozora.user.model.vo;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.Gender;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;
import com.nep.yozora.user.oauth.model.vo.OAuthIdentityVO;

import lombok.Builder;

/**
 * 管理端普通用户详情视图
 */
@Builder
public record UserDetailVO(
        String id,
        String username,
        String email,
        String nickname,
        String avatarUrl,
        AccountStatus status,
        String bio,
        Gender gender,
        LocalDate birthday,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt,
        List<OAuthIdentityVO> oauthIdentities) {

    public static UserDetailVO of(
            UserAccount account,
            UserProfile profile,
            String avatarUrl,
            List<OAuthIdentityVO> oauthIdentities) {
        return builder()
                .id(String.valueOf(account.getId()))
                .username(account.getUsername())
                .email(account.getEmail())
                .nickname(account.getNickname())
                .avatarUrl(avatarUrl)
                .status(account.getStatus())
                .bio(profile.getBio())
                .gender(profile.getGender())
                .birthday(profile.getBirthday())
                .lastLoginAt(account.getLastLoginAt())
                .createdAt(account.getCreatedAt())
                .oauthIdentities(oauthIdentities != null ? oauthIdentities : List.of())
                .build();
    }
}
