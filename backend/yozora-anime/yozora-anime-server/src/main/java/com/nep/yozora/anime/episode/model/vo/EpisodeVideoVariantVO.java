package com.nep.yozora.anime.episode.model.vo;

import com.nep.yozora.file.api.model.dto.VideoHlsVariantDTO;

import lombok.Builder;

/**
 * 分集视频 HLS 清晰度档位视图
 */
@Builder
public record EpisodeVideoVariantVO(
        String label,
        Integer width,
        Integer height,
        Integer videoBitrateKbps,
        Integer audioBitrateKbps,
        String playlistUrl) {

    /**
     * 基于文件服务档位元数据与解析后的公开播放地址构造视图
     *
     * @param dto         清晰度档位元数据
     * @param playlistUrl 可直接拉流的公开子清单地址
     * @return 清晰度档位视图
     */
    public static EpisodeVideoVariantVO of(VideoHlsVariantDTO dto, String playlistUrl) {
        return builder()
                .label(dto.label())
                .width(dto.width())
                .height(dto.height())
                .videoBitrateKbps(dto.videoBitrateKbps())
                .audioBitrateKbps(dto.audioBitrateKbps())
                .playlistUrl(playlistUrl)
                .build();
    }
}
