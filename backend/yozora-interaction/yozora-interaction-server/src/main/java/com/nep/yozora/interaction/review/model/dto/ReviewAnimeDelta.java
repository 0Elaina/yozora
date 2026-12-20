package com.nep.yozora.interaction.review.model.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 评价批量状态变更或逻辑删除后按番剧分组的受影响统计
 */
@Getter
@Setter
public class ReviewAnimeDelta {

    private Long animeId;

    private Integer affectedCount;

    private Integer normalCount;

    private Long scoreSum;

    private Long normalScoreSum;
}
