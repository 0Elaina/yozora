package com.nep.yozora.file.job.model.vo;

import java.util.List;

import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.Builder;

/**
 * 管理端详情页视频 HLS 转码结果视图
 */
@Builder
public record VideoHlsResultVO(
        Integer durationSeconds,
        Integer sourceWidth,
        Integer sourceHeight,
        String masterPlaylistKey,
        String masterPlaylistUrl,
        List<VideoHlsVariantVO> variants) implements FileJobResultVO {

    public VideoHlsResultVO {
        variants = variants == null ? List.of() : List.copyOf(variants);
    }

    public static VideoHlsResultVO of(VideoHlsResultDTO dto, FileProperties.Storage storage) {
        List<VideoHlsVariantVO> variantVOs = dto.variants().stream()
                .map(variant -> VideoHlsVariantVO.of(variant, storage.buildPublicUrl(variant.playlistKey())))
                .toList();
        return builder()
                .durationSeconds(dto.durationSeconds())
                .sourceWidth(dto.sourceWidth())
                .sourceHeight(dto.sourceHeight())
                .masterPlaylistKey(dto.masterPlaylistKey())
                .masterPlaylistUrl(storage.buildPublicUrl(dto.masterPlaylistKey()))
                .variants(variantVOs)
                .build();
    }
}
