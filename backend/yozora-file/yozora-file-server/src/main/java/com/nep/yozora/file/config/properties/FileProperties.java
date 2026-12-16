package com.nep.yozora.file.config.properties;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties(prefix = "yozora.file")
public record FileProperties(
        @NotNull @Valid Storage storage,
        @NotNull @Valid Upload upload,
        @NotNull @Valid Cleanup cleanup,
        @NotNull @Valid Multipart multipart) {

    public record Storage(
            @NotBlank String endpoint,
            @NotBlank String publicBaseUrl,
            @NotBlank String region,
            @NotBlank String accessKey,
            @NotBlank String secretKey,
            @NotBlank String publicBucket,
            @NotBlank String privateBucket,
            @NotNull Boolean pathStyleAccess,
            @NotNull Boolean autoInitBuckets,
            List<String> corsAllowedOrigins,
            @NotNull Duration uploadUrlExpire,
            @NotNull Duration downloadUrlExpire,
            @NotNull @Min(1) @Max(16) Integer uploadConcurrency) {
        public Storage {
            publicBaseUrl = publicBaseUrl == null ? null : publicBaseUrl.strip().replaceAll("/+$", "");
            corsAllowedOrigins = corsAllowedOrigins == null ? List.of() : List.copyOf(corsAllowedOrigins);
        }

        public String resolveBucket(FileVisibility visibility) {
            return switch (visibility) {
                case PUBLIC -> publicBucket;
                case PRIVATE -> privateBucket;
            };
        }

        public String buildPublicUrl(String objectKey) {
            String normalizedKey = objectKey.strip().replaceAll("^/+", "");
            return publicBaseUrl + "/" + normalizedKey;
        }
    }

    public record Upload(
            @NotNull DataSize userMaxSize,
            @NotNull DataSize adminMaxSize) {
        public long maxSizeBytes(AccountType accountType) {
            return switch (accountType) {
                case USER -> userMaxSize.toBytes();
                case ADMIN -> adminMaxSize.toBytes();
            };
        }
    }

    public record Cleanup(
            @NotNull Boolean enabled,
            @NotBlank String cron,
            @NotNull Duration deleteGracePeriod,
            @NotNull Duration unboundExpire,
            @NotNull @Positive Integer batchSize) {

        public Cleanup {
            if (deleteGracePeriod != null && !deleteGracePeriod.isPositive()) {
                throw new IllegalArgumentException("已删文件物理清理宽限期必须大于 0");
            }
            if (unboundExpire != null && !unboundExpire.isPositive()) {
                throw new IllegalArgumentException("未认领文件超时回收时长必须大于 0");
            }
        }
    }

    public record Multipart(
            @NotNull DataSize maxFileSize,
            @NotNull DataSize defaultPartSize,
            @NotNull @Min(1) @Max(10000) Integer maxParts,
            @NotNull @Min(1) @Max(200) Integer maxPresignPartsPerRequest,
            @NotNull Duration sessionExpire,
            @NotNull Duration partUrlExpire) {

        // S3 分片上传允许的最小分片大小（5 MB）
        private static final long MIN_S3_PART_SIZE_BYTES = 5L * 1024 * 1024;
        // 分片大小的向上对齐粒度（1 MB）
        private static final long PART_SIZE_ALIGN_BYTES = 1024L * 1024;

        public Multipart {
            if (maxFileSize != null && maxFileSize.toBytes() <= 0) {
                throw new IllegalArgumentException("分片上传最大文件大小必须大于 0");
            }
            if (defaultPartSize != null
                    && (defaultPartSize.toBytes() < MIN_S3_PART_SIZE_BYTES
                            || defaultPartSize.toBytes() > Integer.MAX_VALUE)) {
                throw new IllegalArgumentException("分片默认大小不得小于 5MB 且不能超过 Integer 最大字节数");
            }
            if (sessionExpire != null && !sessionExpire.isPositive()) {
                throw new IllegalArgumentException("分片上传会话有效期必须大于 0");
            }
            if (partUrlExpire != null && !partUrlExpire.isPositive()) {
                throw new IllegalArgumentException("分片预签名链接有效期必须大于 0");
            }
        }

        /**
         * 根据文件总大小计算合适的分片字节数
         *
         * @param fileSize 文件总字节数
         * @return 单个分片的字节数
         */
        public int resolvePartSizeBytes(long fileSize) {
            long basePartSize = defaultPartSize.toBytes();
            // 默认分片大小未超出最大分片数限制时直接使用默认值
            if (Math.ceilDiv(fileSize, basePartSize) <= maxParts) {
                return (int) basePartSize;
            }

            // 计算满足最大分片数限制所需的最小分片大小并向上对齐
            long minRequired = Math.ceilDiv(fileSize, maxParts);
            long aligned = Math.ceilDiv(minRequired, PART_SIZE_ALIGN_BYTES) * PART_SIZE_ALIGN_BYTES;

            // 返回不小于默认分片大小的最终分片字节数
            return Math.toIntExact(Math.max(basePartSize, aligned));
        }

        /**
         * 计算未完成分片上传任务的自动中止天数
         *
         * @return 自动中止天数
         */
        public int resolveIncompleteAbortDays() {
            // 将会话过期时长按天向上取整
            long sessionDays = Math.ceilDiv(sessionExpire.toHours(), 24L);
            // 在会话过期天数基础上额外缓冲一天并确保至少为一天
            return Math.toIntExact(Math.max(1L, sessionDays + 1L));
        }
    }
}
