package com.nep.yozora.anime.episode.mapper;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.nep.yozora.anime.episode.mapper.model.AnimeEpisodeCount;
import com.nep.yozora.anime.episode.mapper.model.EpisodeNumberKey;
import com.nep.yozora.anime.episode.mapper.model.EpisodeSyncMetadataItem;
import com.nep.yozora.anime.episode.model.dto.EpisodeSortOrderItem;
import com.nep.yozora.anime.episode.model.entity.Episode;
import com.nep.yozora.anime.episode.model.enums.EpisodePublishStatus;
import com.nep.yozora.anime.api.model.enums.EpisodeType;

@Mapper
public interface EpisodeMapper extends BaseMapper<Episode> {

    /**
     * 查询指定番剧下剧集的最大排序值
     *
     * @param animeId 番剧ID
     * @return 最大排序值
     */
    Integer selectMaxSortOrderByAnimeId(@Param("animeId") Long animeId);

    /**
     * 查询指定番剧下已存在的剧集编号键列表
     *
     * @param animeId 番剧ID
     * @param keys    待检查的剧集编号键集合
     * @return 已存在的剧集编号键列表
     */
    List<EpisodeNumberKey> selectExistingNumberKeys(
            @Param("animeId") Long animeId,
            @Param("keys") Collection<EpisodeNumberKey> keys);

    /**
     * 批量更新指定番剧下剧集的排序值
     *
     * @param animeId   番剧ID
     * @param items     剧集排序项列表
     * @param updatedAt 更新时间
     * @return 受影响的行数
     */
    int batchUpdateSortOrders(
            @Param("animeId") Long animeId,
            @Param("items") List<EpisodeSortOrderItem> items,
            @Param("updatedAt") OffsetDateTime updatedAt);

    /**
     * 批量统计指定动漫的剧集数量
     *
     * @param animeIds      动漫ID列表
     * @param publishStatus 剧集发布状态
     * @param episodeType   剧集类型
     * @return 动漫剧集数量统计列表
     */
    List<AnimeEpisodeCount> countByAnimeIds(
            @Param("animeIds") List<Long> animeIds,
            @Param("publishStatus") EpisodePublishStatus publishStatus,
            @Param("episodeType") EpisodeType episodeType);

    /**
     * 按主键加行锁查询未删除分集记录
     *
     * @param id 分集 ID
     * @return 未删除分集实体，不存在或已删除时返回 null
     */
    Episode selectActiveByIdForUpdate(@Param("id") Long id);

    /**
     * 按番剧 ID 加行锁并按主键有序查询未删除分集列表
     */
    List<Episode> selectActiveByAnimeIdForUpdate(@Param("animeId") Long animeId);

    /**
     * 批量更新分集同步元数据字段（严格限定 title/original_title/summary/air_date，支持写回空值）
     */
    int batchUpdateSyncedMetadata(
            @Param("animeId") Long animeId,
            @Param("items") List<EpisodeSyncMetadataItem> items,
            @Param("updatedAt") OffsetDateTime updatedAt);
}
