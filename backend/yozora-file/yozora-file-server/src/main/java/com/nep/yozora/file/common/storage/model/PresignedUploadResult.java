package com.nep.yozora.file.common.storage.model;

import java.time.OffsetDateTime;
import java.util.Map;

public record PresignedUploadResult(
        String uploadUrl,
        Map<String, String> headers,
        OffsetDateTime expiresAt) {

}
