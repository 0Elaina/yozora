package com.nep.yozora.file.config.properties;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties(prefix = "yozora.file")
public record FileProperties(
        @NotNull @Valid Storage storage,
        @NotNull @Valid Upload upload,
        @NotNull @Valid Cleanup cleanup) {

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
            @NotNull Duration downloadUrlExpire) {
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
            @NotNull @Positive Integer batchSize) {

    }
}
