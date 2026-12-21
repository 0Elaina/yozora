package com.nep.yozora.search.common.model.doc;

/**
 * 番剧 ES 文档内嵌有序标签项（用于展示回显，不建倒排索引）
 */
public record AnimeEsTag(
        Long id,
        String name) {
}
