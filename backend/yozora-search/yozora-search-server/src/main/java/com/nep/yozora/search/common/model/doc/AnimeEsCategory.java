package com.nep.yozora.search.common.model.doc;

/**
 * 番剧 ES 文档内嵌分类对象
 */
public record AnimeEsCategory(
        Long id,
        String code,
        String name) {
}
