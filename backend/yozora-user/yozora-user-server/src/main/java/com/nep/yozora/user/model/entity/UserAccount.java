package com.nep.yozora.user.model.entity;

import java.time.OffsetDateTime;

import org.springframework.util.StringUtils;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.user.api.model.dto.UserSummaryDTO;
import com.nep.yozora.user.api.model.enums.AccountStatus;
import com.nep.yozora.user.api.model.enums.RoleCode;

import lombok.Getter;
import lombok.Setter;

/**
 * 统一账号实体，映射 user_accounts 表
 */
@Getter
@Setter
@TableName("user_accounts")
public class UserAccount {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private AccountType accountType;
    private String username;
    private String email;
    private String nickname;
    private Long avatarFileId;
    private String avatarObjectKey;
    private String passwordHash;
    private RoleCode role;
    private AccountStatus status;
    private OffsetDateTime lastLoginAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public boolean hasPassword() {
        return StringUtils.hasText(passwordHash);
    }

    public UserSummaryDTO toSummaryDTO(String resolvedAvatarUrl) {
        return UserSummaryDTO.builder()
                .id(id)
                .accountType(accountType)
                .username(username)
                .nickname(nickname)
                .avatarUrl(resolvedAvatarUrl)
                .status(status)
                .build();
    }
}
