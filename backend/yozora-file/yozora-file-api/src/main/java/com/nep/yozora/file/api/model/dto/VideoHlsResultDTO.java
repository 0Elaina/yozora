package com.nep.yozora.file.api.model.dto;

import java.util.List;

import lombok.Builder;

/**
 * 视频 HLS 多清晰度转码产物汇总模型
 */
@Builder
public record VideoHlsResultDTO(
        Integer durationSeconds,
        Integer sourceWidth,
        Integer sourceHeight,
        String masterPlaylistKey,
        List<VideoHlsVariantDTO> variants) implements FileJobResult {

    public VideoHlsResultDTO {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }
}
