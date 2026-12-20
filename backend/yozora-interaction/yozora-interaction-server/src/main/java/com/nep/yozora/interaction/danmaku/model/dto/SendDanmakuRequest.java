package com.nep.yozora.interaction.danmaku.model.dto;

import java.util.Locale;

import com.nep.yozora.interaction.danmaku.constants.DanmakuConstants;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuMode;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 发送分集弹幕请求参数
 */
public record SendDanmakuRequest(
        @NotNull(message = "弹幕时间点不能为空")
        @Min(value = 0, message = "弹幕时间点不能小于 0")
        Integer timeMs,

        DanmakuMode mode,

        @Pattern(regexp = DanmakuConstants.COLOR_PATTERN, message = "弹幕颜色格式须为 #RRGGBB")
        String color,

        @NotBlank(message = "弹幕内容不能为空")
        @Size(max = DanmakuConstants.CONTENT_MAX_LENGTH, message = "弹幕内容长度不能超过 100 个字符")
        @Pattern(regexp = DanmakuConstants.NO_CONTROL_CHAR_PATTERN, message = "弹幕内容不能包含换行或控制字符")
        String content) {

    public SendDanmakuRequest {
        mode = mode != null ? mode : DanmakuMode.SCROLL;
        color = color != null ? color.toUpperCase(Locale.ROOT) : DanmakuConstants.DEFAULT_COLOR;
        content = content != null ? content.strip() : null;
    }
}
