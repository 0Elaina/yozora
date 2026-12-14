package com.nep.yozora.file.common.storage.model;

public record UploadedPartMeta(
        int partNumber,
        String eTag,
        long size) {

}
