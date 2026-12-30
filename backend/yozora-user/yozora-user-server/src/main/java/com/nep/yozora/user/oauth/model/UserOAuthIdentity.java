package com.nep.yozora.user.oauth.model;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Getter;
import lombok.Setter;

/**
 * 用户第三方 OAuth 账号绑定实体，映射 user_oauth_identities 表
 */
@Getter
@Setter
@TableName("user_oauth_identities")
public class UserOAuthIdentity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;
    private OAuthProvider provider;
    private String providerUserId;
    private String providerUsername;
    private String providerEmail;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
