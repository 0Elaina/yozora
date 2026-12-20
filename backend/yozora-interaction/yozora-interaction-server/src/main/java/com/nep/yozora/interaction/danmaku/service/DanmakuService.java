package com.nep.yozora.interaction.danmaku.service;

import java.util.List;

import com.nep.yozora.interaction.danmaku.model.dto.SendDanmakuRequest;
import com.nep.yozora.interaction.danmaku.model.vo.DanmakuVO;

public interface DanmakuService {

    /**
     * 按分集拉取最新 N 条正常弹幕并按时间轴正序返回
     *
     * @param episodeId     分集 ID
     * @param currentUserId 当前普通用户 ID，未登录或非普通用户时为 null
     * @return 时间轴弹幕列表
     */
    List<DanmakuVO> listEpisodeDanmakus(Long episodeId, Long currentUserId);

    /**
     * 普通用户向指定可播分集发送弹幕
     *
     * @param userId    发送者用户 ID
     * @param episodeId 分集 ID
     * @param request   发送弹幕请求参数
     * @return 新建弹幕视图
     */
    DanmakuVO sendDanmaku(Long userId, Long episodeId, SendDanmakuRequest request);

    /**
     * 普通用户逻辑删除本人发送的可见弹幕
     *
     * @param userId    当前普通用户 ID
     * @param danmakuId 弹幕 ID
     */
    void deleteOwnDanmaku(Long userId, Long danmakuId);
}
