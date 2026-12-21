package com.nep.yozora.anime.sync.provider.bangumi.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Bangumi /calendar 每日放送表响应载荷
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record BangumiCalendarPayload(
        BangumiWeekday weekday,
        List<BangumiCalendarItem> items) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiWeekday(Integer id, String en, String cn, String ja) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BangumiCalendarItem(
            Long id,
            Integer type,
            String name,
            @JsonProperty("name_cn") String nameCn,
            String summary,
            @JsonProperty("air_date") String airDate,
            @JsonProperty("air_weekday") Integer airWeekday,
            Integer eps,
            BangumiSubjectPayload.BangumiImages images,
            BangumiSubjectPayload.BangumiRating rating) {
    }
}
