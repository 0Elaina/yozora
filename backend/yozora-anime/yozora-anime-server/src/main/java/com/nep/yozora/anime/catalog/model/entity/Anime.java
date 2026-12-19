package com.nep.yozora.anime.catalog.model.entity;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.anime.api.model.dto.AnimeInternalSummaryDTO;
import com.nep.yozora.anime.api.model.enums.AnimeSeason;
import com.nep.yozora.anime.api.model.enums.BroadcastStatus;
import com.nep.yozora.anime.catalog.model.enums.AnimeRegion;
import com.nep.yozora.anime.catalog.model.enums.PublishStatus;
import com.nep.yozora.common.mybatis.handler.PgJsonbTypeHandler;

import lombok.Getter;
import lombok.Setter;

/**
 * 番剧主表实体，映射 animes 表
 */
@Getter
@Setter
@TableName(value = "animes", autoResultMap = true)
public class Anime {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String title;
    private String originalTitle;

    @TableField(typeHandler = PgJsonbTypeHandler.class)
    private List<String> aliases;

    private String summary;
    private Long categoryId;

    private Long coverFileId;
    private String coverObjectKey;
    private Long bannerFileId;
    private String bannerObjectKey;

    private String studio;
    private AnimeRegion region;
    private LocalDate releaseDate;
    private Integer releaseYear;
    private AnimeSeason releaseSeason;
    private DayOfWeek broadcastWeekday;
    private Integer totalEpisodes;

    private BroadcastStatus broadcastStatus;
    private PublishStatus publishStatus;
    private OffsetDateTime deletedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public AnimeInternalSummaryDTO toInternalSummaryDTO(String resolvedCoverUrl, int publishedEpisodeCount) {
        boolean available = deletedAt == null && publishStatus == PublishStatus.PUBLISHED;
        return AnimeInternalSummaryDTO.builder()
                .id(id)
                .title(title)
                .originalTitle(originalTitle)
                .coverUrl(deletedAt == null ? resolvedCoverUrl : null)
                .releaseYear(releaseYear)
                .releaseSeason(releaseSeason)
                .totalEpisodes(totalEpisodes)
                .publishedEpisodeCount(available ? publishedEpisodeCount : 0)
                .broadcastStatus(broadcastStatus)
                .available(available)
                .build();
    }
}
