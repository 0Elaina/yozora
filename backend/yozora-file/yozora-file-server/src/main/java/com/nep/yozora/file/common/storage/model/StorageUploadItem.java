package com.nep.yozora.file.common.storage.model;

import java.nio.file.Path;

import lombok.Builder;

@Builder
public record StorageUploadItem(
                Path sourceFile,
                String objectKey,
                String contentType,
                String cacheControl) {

}
