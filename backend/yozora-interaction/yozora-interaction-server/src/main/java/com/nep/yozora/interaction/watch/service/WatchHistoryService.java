package com.nep.yozora.interaction.watch.service;

import java.util.List;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.watch.model.vo.WatchHistoryItemVO;

public interface WatchHistoryService {
    /**
     * 分页查询指定用户的观看历史列表
     *
     * @param userId 用户 ID
     * @param query  分页查询参数
     * @return 观看历史卡片分页结果
     */
    PageResult<WatchHistoryItemVO> pageHistories(Long userId, PageQuery query);

    /**
     * 批量删除指定用户的观看历史记录
     *
     * @param userId   用户 ID
     * @param animeIds 番剧 ID 列表
     */
    void deleteHistories(Long userId, List<Long> animeIds);

    /**
     * 清空指定用户的全部观看历史记录
     *
     * @param userId 用户 ID
     */
    void clearHistories(Long userId);
}
