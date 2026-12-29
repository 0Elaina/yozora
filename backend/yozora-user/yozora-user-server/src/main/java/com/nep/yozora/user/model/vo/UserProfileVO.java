package com.nep.yozora.user.model.vo;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.nep.yozora.user.api.model.enums.Gender;
import com.nep.yozora.user.model.entity.UserAccount;
import com.nep.yozora.user.model.entity.UserProfile;

import lombok.Builder;

/**
 * C 端用户个人资料视图
 */
@Builder
public record UserProfileVO(
        String id,
        String username,
        String email,
        String nickname,
        String avatarUrl,
        String bio,
        Gender gender,
        LocalDate birthday,
        boolean hasPassword,
        OffsetDateTime createdAt) {

    public static UserProfileVO of(UserAccount account, UserProfile profile, String avatarUrl) {
        return builder()
                .id(String.valueOf(account.getId()))
                .username(account.getUsername())
                .email(account.getEmail())
                .nickname(account.getNickname())
                .avatarUrl(avatarUrl)
                .bio(profile.getBio())
                .gender(profile.getGender())
                .birthday(profile.getBirthday())
                .hasPassword(account.hasPassword())
                .createdAt(account.getCreatedAt())
                .build();
    }
}
