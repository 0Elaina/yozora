package com.nep.yozora.anime.catalog.model.vo;

import com.nep.yozora.anime.tag.model.entity.Tag;

/**
 * 番剧视图内嵌标签摘要
 */
public record AnimeTagBriefVO(
        String id,
        String name) {

    public static AnimeTagBriefVO of(Tag tag) {
        return new AnimeTagBriefVO(String.valueOf(tag.getId()), tag.getName());
    }
}
