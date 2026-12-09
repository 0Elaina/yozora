package com.nep.yozora.anime.catalog.service;

import java.util.List;

import com.nep.yozora.anime.catalog.model.dto.AnimePageQuery;
import com.nep.yozora.anime.catalog.model.dto.AnimePublicQuery;
import com.nep.yozora.anime.catalog.model.vo.AnimeCalendarDayVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeListVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageDetailVO;
import com.nep.yozora.anime.catalog.model.vo.AnimeManageListVO;
import com.nep.yozora.common.core.response.PageResult;

public interface AnimeQueryService {

    /**
     * 按公开检索条件分页查询番剧列表
     *
     * @param query 番剧公开检索查询参数
     * @return 番剧列表分页结果
     */
    PageResult<AnimeListVO> pagePublicAnimes(AnimePublicQuery query);

    /**
     * 根据番剧 ID 获取公开番剧详情信息
     *
     * @param animeId 番剧 ID
     * @return 番剧详情视图对象
     */
    AnimeDetailVO getPublicAnimeDetail(Long animeId);

    /**
     * 查询按星期分组的追番日历列表，优先读取缓存
     *
     * @return 追番日历按天分组视图列表
     */
    List<AnimeCalendarDayVO> listCalendar();

    /**
     * 分页查询管理端番剧列表
     *
     * @param query 番剧分页查询参数
     * @return 管理端番剧列表分页结果
     */
    PageResult<AnimeManageListVO> pageManageAnimes(AnimePageQuery query);

    /**
     * 根据番剧 ID 获取管理端番剧详情信息
     *
     * @param animeId 番剧 ID
     * @return 番剧详情视图对象
     */
    AnimeManageDetailVO getManageAnimeDetail(Long animeId);

    /**
     * 清理追番日历缓存
     */
    void evictCalendarCache();
}
