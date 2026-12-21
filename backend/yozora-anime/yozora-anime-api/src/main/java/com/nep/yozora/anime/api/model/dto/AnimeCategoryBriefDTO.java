package com.nep.yozora.anime.api.model.dto;

/**
 * 番剧分类内部简要信息
 *
 * @param id   分类 ID
 * @param code 分类编码
 * @param name 分类名称
 */
public record AnimeCategoryBriefDTO(
        Long id,
        String code,
        String name) {
}
