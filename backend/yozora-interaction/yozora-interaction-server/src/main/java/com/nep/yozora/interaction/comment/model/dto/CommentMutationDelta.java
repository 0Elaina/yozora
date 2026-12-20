package com.nep.yozora.interaction.comment.model.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 评论批量状态变更或逻辑删除后按番剧/主楼分组的受影响统计
 */
@Getter
@Setter
public class CommentMutationDelta {

    private Long animeId;

    private Long effectiveRootId;

    private Boolean rootComment;

    private Integer affectedCount;

    private Integer normalCount;
}
