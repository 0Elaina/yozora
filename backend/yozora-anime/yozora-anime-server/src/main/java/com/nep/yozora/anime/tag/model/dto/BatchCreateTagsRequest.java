package com.nep.yozora.anime.tag.model.dto;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/**
 * 管理端批量新增标签请求
 */
public record BatchCreateTagsRequest(
        @NotEmpty(message = "标签名称列表不能为空")
        @Size(max = 100, message = "单次最多新增 100 个标签")
        List<@NotBlank(message = "标签名称不能为空") @Size(max = 32, message = "标签名称长度不能超过 32 个字符") String> names) {
}
