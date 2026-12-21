package com.nep.yozora.anime.api.model.dto;

/**
 * 番剧标签内部简要信息
 *
 * @param id   标签 ID
 * @param name 标签名称
 */
public record AnimeTagBriefDTO(
        Long id,
        String name) {
}
