package com.nep.yozora.file.api.model.dto;

/**
 * 单个 HLS 清晰度档位产物元数据
 */
public record VideoHlsVariantDTO(
        String label,
        Integer width,
        Integer height,
        Integer videoBitrateKbps,
        Integer audioBitrateKbps,
        String playlistKey) {
}
