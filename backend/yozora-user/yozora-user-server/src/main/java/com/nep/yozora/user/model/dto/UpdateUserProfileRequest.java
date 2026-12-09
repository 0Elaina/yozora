package com.nep.yozora.user.model.dto;

import java.time.LocalDate;

import com.nep.yozora.user.api.model.enums.Gender;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * C 端用户编辑个人基础资料请求
 */
public record UpdateUserProfileRequest(
        @NotBlank(message = "昵称不能为空")
        @Size(max = 48, message = "昵称长度不能超过 48 个字符")
        String nickname,

        @Size(max = 200, message = "个人简介长度不能超过 200 个字符")
        String bio,

        @NotNull(message = "性别不能为空")
        Gender gender,

        @PastOrPresent(message = "生日不能晚于当前日期")
        LocalDate birthday) {
}
