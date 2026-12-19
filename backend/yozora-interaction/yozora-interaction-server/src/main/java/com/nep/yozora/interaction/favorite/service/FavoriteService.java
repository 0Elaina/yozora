package com.nep.yozora.interaction.favorite.service;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.favorite.model.vo.FavoriteItemVO;

public interface FavoriteService {

    /**
     * 幂等收藏指定番剧
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     */
    void addFavorite(Long userId, Long animeId);

    /**
     * 幂等取消收藏指定番剧
     *
     * @param userId  用户 ID
     * @param animeId 番剧 ID
     */
    void removeFavorite(Long userId, Long animeId);

    /**
     * 分页查询指定用户的收藏列表
     *
     * @param userId 用户 ID
     * @param query  分页查询参数
     * @return 收藏番剧卡片分页结果
     */
    PageResult<FavoriteItemVO> pageFavorites(Long userId, PageQuery query);
}
