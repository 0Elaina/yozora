package com.nep.yozora.file.common.storage.model;

import java.time.OffsetDateTime;

public record PresignedPartResult(
        int partNumber,
        String uploadUrl,
        OffsetDateTime expiresAt) {

}
