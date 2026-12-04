package com.nep.yozora.file.utils;

import java.time.OffsetDateTime;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.model.enums.FileType;

public final class ObjectKeyUtils {
    private ObjectKeyUtils() {
    }

    public static String generateObjectKey(
            FileType fileType,
            Long fileId,
            OffsetDateTime timestamp) {
        String prefix = fileType.getCategory().getKeyPrefix();
        String yearMonth = timestamp.format(TimeUtils.YEAR_MONTH_FORMATTER);
        return prefix + "/" + yearMonth + "/" + fileId + "." + fileType.getExtension();
    }

}
