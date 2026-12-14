package com.nep.yozora.file.multipart.model.vo;

import com.nep.yozora.file.common.storage.model.UploadedPartMeta;

import lombok.Builder;

/**
 * 已上传分片进度视图
 */
@Builder
public record UploadedPartVO(
        Integer partNumber,
        String etag,
        Long size) {

    public static UploadedPartVO of(UploadedPartMeta meta) {
        return builder()
                .partNumber(meta.partNumber())
                .etag(meta.eTag() != null ? meta.eTag().replace("\"", "") : null)
                .size(meta.size())
                .build();
    }
}
