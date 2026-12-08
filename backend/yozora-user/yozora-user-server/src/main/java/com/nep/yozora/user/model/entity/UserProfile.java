package com.nep.yozora.user.model.entity;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.user.api.model.enums.Gender;

import lombok.Getter;
import lombok.Setter;

/**
 * C 端用户资料实体，映射 user_profiles 表（与 user_accounts.id 1:1 共享主键）
 */
@Getter
@Setter
@TableName("user_profiles")
public class UserProfile {

    @TableId(value = "user_id", type = IdType.INPUT)
    private Long userId;

    private String bio;
    private Gender gender;
    private LocalDate birthday;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;
}
