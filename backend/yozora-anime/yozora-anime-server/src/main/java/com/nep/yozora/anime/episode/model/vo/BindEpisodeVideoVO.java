package com.nep.yozora.anime.episode.model.vo;

import lombok.Builder;

/**
 * 管理端绑定分集视频并触发转码响应视图
 */
@Builder
public record BindEpisodeVideoVO(String videoId) {
}
