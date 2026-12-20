package com.nep.yozora.interaction.danmaku.model.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 弹幕批量状态变更或逻辑删除后按番剧分组的受影响统计
 */
@Getter
@Setter
public class DanmakuAnimeDelta {

    private Long animeId;

    private Integer affectedCount;

    private Integer normalCount;
}
