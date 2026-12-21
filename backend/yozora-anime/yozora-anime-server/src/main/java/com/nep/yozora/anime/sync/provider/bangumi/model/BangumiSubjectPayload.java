package com.nep.yozora.anime.sync.provider.bangumi.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.JsonNode;

/**
 * Bangumi API v0 条目详情与搜索响应载荷（字段均为可空包装类型，兼容 Jackson 3 严格反序列化）
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BangumiSubjectPayload(
        Long id,
        Integer type,
        String name,
        @JsonProperty("name_cn") String nameCn,
        String summary,
        String date,
        String platform,
        Integer eps,
        @JsonProperty("total_episodes") Integer totalEpisodes,
        String image,
        BangumiImages images,
        BangumiRating rating,
        List<BangumiInfoboxItem> infobox,
        List<BangumiTag> tags) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiImages(
            String large,
            String common,
            String medium,
            String small,
            String grid) {

        public String bestCoverUrl() {
            if (large != null && !large.isBlank()) {
                return large.strip();
            }
            if (common != null && !common.isBlank()) {
                return common.strip();
            }
            if (medium != null && !medium.isBlank()) {
                return medium.strip();
            }
            return null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiRating(Double score, Integer total) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiInfoboxItem(String key, JsonNode value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiTag(String name, Integer count) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiSearchResponse(
            Long total,
            Integer limit,
            Integer offset,
            List<BangumiSubjectPayload> data) {
    }
}
