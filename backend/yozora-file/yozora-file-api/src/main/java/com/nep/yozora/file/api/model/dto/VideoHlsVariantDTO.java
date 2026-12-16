package com.nep.yozora.file.api.model.dto;

import lombok.Builder;

/**
 * 单个 HLS 清晰度档位产物元数据
 */
@Builder
public record VideoHlsVariantDTO(
                String label,
                Integer width,
                Integer height,
                Integer videoBitrateKbps,
                Integer audioBitrateKbps,
                String playlistKey) {
}
