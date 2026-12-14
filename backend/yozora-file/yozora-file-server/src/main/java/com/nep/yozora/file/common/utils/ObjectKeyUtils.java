package com.nep.yozora.file.common.utils;

import java.time.OffsetDateTime;

import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.common.enums.FileType;

public final class ObjectKeyUtils {
    private ObjectKeyUtils() {
    }

    /**
     * 上传暂存区对象键前缀
     */
    public static final String STAGING_PREFIX = "staging/";

    /**
     * 按文件分类、年月与文件 ID 生成标准对象键
     *
     * @param fileType  文件类型
     * @param fileId    文件 ID
     * @param timestamp 用于按年月分目录的时间戳
     * @return 标准对象键路径
     */
    public static String generateObjectKey(
            FileType fileType,
            Long fileId,
            OffsetDateTime timestamp) {
        // 拼接分类前缀、年月目录与带扩展名的文件名
        String prefix = fileType.getCategory().getKeyPrefix();
        String yearMonth = timestamp.format(TimeUtils.YEAR_MONTH_FORMATTER);
        return prefix + "/" + yearMonth + "/" + fileId + "." + fileType.getExtension();
    }

    /**
     * 将标准对象键转换为暂存区对象键
     *
     * @param objectKey 原始对象键
     * @return 带暂存区前缀的对象键
     */
    public static String toStagingKey(String objectKey) {
        // 去除首尾空白与开头的斜杠
        String normalized = objectKey.strip().replaceAll("^/+", "");
        // 已包含暂存前缀时直接返回，避免重复拼接
        if (normalized.startsWith(STAGING_PREFIX)) {
            return normalized;
        }
        return STAGING_PREFIX + normalized;
    }

}