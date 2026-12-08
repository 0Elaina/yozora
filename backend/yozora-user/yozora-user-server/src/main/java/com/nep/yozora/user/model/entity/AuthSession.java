package com.nep.yozora.user.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.common.core.context.AccountType;

import lombok.Getter;
import lombok.Setter;

/**
 * 认证会话实体，映射 auth_sessions 表
 */
@Getter
@Setter
@TableName("auth_sessions")
public class AuthSession {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long accountId;
    private AccountType accountType;
    private String refreshJti;
    private String userAgent;
    private String ipAddress;
    private OffsetDateTime expiresAt;
    private OffsetDateTime revokedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
