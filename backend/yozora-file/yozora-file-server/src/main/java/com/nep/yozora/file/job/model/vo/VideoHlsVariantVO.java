package com.nep.yozora.file.job.model.vo;

import com.nep.yozora.file.api.model.dto.VideoHlsVariantDTO;

import lombok.Builder;

/**
 * 管理端详情页单个 HLS 清晰度档位视图
 */
@Builder
public record VideoHlsVariantVO(
        String label,
        Integer width,
        Integer height,
        Integer videoBitrateKbps,
        Integer audioBitrateKbps,
        String playlistKey,
        String playlistUrl) {

    public static VideoHlsVariantVO of(VideoHlsVariantDTO dto, String playlistUrl) {
        return builder()
                .label(dto.label())
                .width(dto.width())
                .height(dto.height())
                .videoBitrateKbps(dto.videoBitrateKbps())
                .audioBitrateKbps(dto.audioBitrateKbps())
                .playlistKey(dto.playlistKey())
                .playlistUrl(playlistUrl)
                .build();
    }
}
