package com.nep.yozora.interaction.danmaku.service;

import java.util.List;

import com.nep.yozora.common.core.response.PageResult;
import com.nep.yozora.interaction.danmaku.model.dto.DanmakuPageQuery;
import com.nep.yozora.interaction.danmaku.model.enums.DanmakuStatus;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuManageItemVO;

public interface DanmakuManageService {

    /**
     * 多维度分页检索未逻辑删除的弹幕列表
     *
     * @param query 检索与分页参数
     * @return 弹幕治理分页结果
     */
    PageResult<DanmakuManageItemVO> pageDanmakus(DanmakuPageQuery query);

    /**
     * 更新单条未逻辑删除弹幕的治理状态（NORMAL / HIDDEN）
     *
     * @param danmakuId    弹幕 ID
     * @param targetStatus 目标状态
     */
    void updateStatus(Long danmakuId, DanmakuStatus targetStatus);

    /**
     * 批量更新未逻辑删除弹幕的治理状态（NORMAL / HIDDEN）
     *
     * @param danmakuIds   弹幕 ID 列表
     * @param targetStatus 目标状态
     */
    void batchUpdateStatus(List<Long> danmakuIds, DanmakuStatus targetStatus);

    /**
     * 逻辑删除单条未删除弹幕
     *
     * @param danmakuId 弹幕 ID
     */
    void deleteDanmaku(Long danmakuId);

    /**
     * 批量逻辑删除未删除弹幕
     *
     * @param danmakuIds 弹幕 ID 列表
     */
    void batchDeleteDanmakus(List<Long> danmakuIds);
}
