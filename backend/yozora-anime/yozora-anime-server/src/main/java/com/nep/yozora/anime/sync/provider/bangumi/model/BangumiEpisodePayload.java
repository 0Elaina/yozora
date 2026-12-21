package com.nep.yozora.anime.sync.provider.bangumi.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bangumi API v0 分集列表响应载荷
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BangumiEpisodePayload(
        Long id,
        Integer type,
        String name,
        @JsonProperty("name_cn") String nameCn,
        Double sort,
        Double ep,
        String airdate,
        String desc) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiEpisodePageResponse(
            Integer total,
            Integer limit,
            Integer offset,
            List<BangumiEpisodePayload> data) {
    }
}
