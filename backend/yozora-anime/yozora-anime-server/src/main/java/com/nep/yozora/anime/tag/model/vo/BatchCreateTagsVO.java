package com.nep.yozora.anime.tag.model.vo;

import java.util.List;

/**
 * 管理端批量新增标签结果摘要
 */
public record BatchCreateTagsVO(
        int createdCount,
        List<String> skippedNames) {
}
