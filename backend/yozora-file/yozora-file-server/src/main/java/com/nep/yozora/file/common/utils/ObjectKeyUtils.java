package com.nep.yozora.file.common.utils;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.common.enums.FileType;

public final class ObjectKeyUtils {
    private ObjectKeyUtils() {
    }

    /**
     * 上传暂存区对象键前缀
     */
    public static final String STAGING_PREFIX = "staging/";

    /**
     * HLS 转码产物目录根前缀
     */
    public static final String HLS_PREFIX = "hls/";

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
        return buildObjectKey(fileType, String.valueOf(fileId), timestamp);
    }

    /**
     * 按文件分类、年月与随机 UUID 生成与主键解耦的标准对象键
     *
     * @param fileType  文件类型
     * @param timestamp 用于按年月分目录的时间戳
     * @return 标准对象键路径
     */
    public static String generateObjectKey(
            FileType fileType,
            OffsetDateTime timestamp) {
        String objectName = UUID.randomUUID().toString().replace("-", "");
        return buildObjectKey(fileType, objectName, timestamp);
    }

    private static String buildObjectKey(
            FileType fileType,
            String objectName,
            OffsetDateTime timestamp) {
        String prefix = fileType.getCategory().getKeyPrefix();
        String yearMonth = timestamp.format(TimeUtils.YEAR_MONTH_FORMATTER);
        return prefix + "/" + yearMonth + "/" + objectName + "." + fileType.getExtension();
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

    /**
     * 清洗原始文件名，移除换行符与目录路径前缀
     *
     * @param originalName 原始文件名
     * @return 清洗后的纯文件名
     */
    public static String sanitizeOriginalName(String originalName) {
        // 替换换行符并截取最后一个路径分隔符后的文件名
        String cleaned = originalName.strip().replace('\r', ' ').replace('\n', ' ');
        int slashIndex = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
        if (slashIndex >= 0) {
            cleaned = cleaned.substring(slashIndex + 1).strip();
        }
        if (!StringUtils.hasText(cleaned)) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "原始文件名不能为空");
        }
        return cleaned;
    }

    /**
     * 按任务类型、年月与任务 ID 生成标准产物目录前缀（固定以 / 结尾）
     *
     * @param jobType   处理任务类型
     * @param jobId     处理任务 ID
     * @param timestamp 用于按年月分目录的时间戳
     * @return 产物目录对象前缀
     */
    public static String generateJobOutputPrefix(FileJobType jobType, Long jobId, OffsetDateTime timestamp) {
        if (jobType == null) {
            throw new IllegalArgumentException("处理任务类型不能为空");
        }
        if (jobId == null || jobId <= 0) {
            throw new IllegalArgumentException("任务 ID 必须为正数");
        }
        if (timestamp == null) {
            throw new IllegalArgumentException("时间戳不能为空");
        }
        String yearMonth = timestamp.format(TimeUtils.YEAR_MONTH_FORMATTER);
        return jobType.getOutputDirPrefix() + "/" + yearMonth + "/" + jobId + "/";
    }

    /**
     * 规范化并校验对象目录前缀
     * 去除首尾空白字符及开头的斜杠，并拦截空值、不以斜杠结尾或包含上级目录跳转的非法路径
     *
     * @param prefix 原始对象目录前缀
     * @return 规范化后的目录前缀
     */
    public static String normalizeDirectoryPrefix(String prefix) {
        // 校验原始前缀是否为空白
        if (!StringUtils.hasText(prefix)) {
            throw new IllegalArgumentException("对象目录前缀不能为空");
        }

        // 去除首尾空白并移除开头的所有斜杠
        String normalized = prefix.strip().replaceAll("^/+", "");

        // 校验处理后的结果，要求非空、必须以斜杠结尾且不包含路径穿越
        if (!StringUtils.hasText(normalized)
                || !normalized.endsWith("/")
                || normalized.contains("..")) {
            throw new IllegalArgumentException("对象目录前缀不合法: " + prefix);
        }

        return normalized;
    }

    /**
     * 规范化并严格校验 HLS 产物目录前缀安全护栏
     * 强制要求以 hls/ 开头、以 / 结尾、不含路径穿越且至少包含 hls/yyyy/MM/id/ 四级目录，防止误删父级或整桶对象
     *
     * @param prefix 原始 HLS 产物目录前缀
     * @return 校验通过并规范化后的目录前缀
     */
    public static String normalizeHlsOutputPrefix(String prefix) {
        String normalized = normalizeDirectoryPrefix(prefix);
        if (!normalized.startsWith(HLS_PREFIX)) {
            throw new IllegalArgumentException("HLS 产物目录前缀必须以 " + HLS_PREFIX + " 开头: " + prefix);
        }
        String[] segments = normalized.split("/");
        if (segments.length < 4) {
            throw new IllegalArgumentException("HLS 产物目录前缀层级不足，拒绝操作: " + prefix);
        }
        for (String segment : segments) {
            if (!StringUtils.hasText(segment)) {
                throw new IllegalArgumentException("HLS 产物目录前缀包含空路径段: " + prefix);
            }
        }
        return normalized;
    }

}