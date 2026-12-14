package com.nep.yozora.file.common.storage.model;

public record StoredObjectMeta(
        long contentLength,
        String contentType,
        String eTag) {

}
