package com.nep.yozora.anime.catalog.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.nep.yozora.anime.catalog.model.dto.AnimePublicQuery;
import com.nep.yozora.anime.catalog.model.entity.Anime;
import com.nep.yozora.anime.catalog.model.enums.AnimeSortBy;

@Mapper
public interface AnimeMapper extends BaseMapper<Anime> {

    /**
     * 按公开检索条件分页查询番剧列表
     *
     * @param page   分页参数对象
     * @param query  公开检索条件
     * @param tagIds 标签 ID 列表
     * @param sort   排序方式
     * @return 番剧分页结果
     */
    IPage<Anime> selectPublicPage(
            IPage<Anime> page,
            @Param("query") AnimePublicQuery query,
            @Param("tagIds") List<Long> tagIds,
            @Param("tagCount") int tagCount,
            @Param("sort") AnimeSortBy sort);

    /**
     * 查询追番日历展示所需的番剧列表
     *
     * @return 追番日历番剧列表
     */
    List<Anime> selectCalendarAnimes();

    /**
     * 行锁查询单条未逻辑删除的番剧记录
     *
     * @param animeId 番剧 ID
     * @return 番剧实体（不存在或已删除时返回 null）
     */
    Anime selectActiveByIdForUpdate(@Param("animeId") Long animeId);

    /**
     * 按主键升序行锁查询多条未逻辑删除的番剧记录（防并发批量删除交叉死锁）
     *
     * @param animeIds 番剧 ID 列表
     * @return 番剧实体列表
     */
    List<Anime> selectActiveByIdsForUpdate(@Param("animeIds") List<Long> animeIds);
}