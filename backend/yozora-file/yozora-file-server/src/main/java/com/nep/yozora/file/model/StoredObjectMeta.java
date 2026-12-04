package com.nep.yozora.file.model;

public record StoredObjectMeta(
        long contentLength,
        String contentType,
        String eTag) {

}
