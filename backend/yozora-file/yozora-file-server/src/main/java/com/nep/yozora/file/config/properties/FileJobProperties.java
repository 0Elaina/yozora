package com.nep.yozora.file.config.properties;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 文件异步处理任务配置项
 */
@Validated
@ConfigurationProperties(prefix = "yozora.file.job")
public record FileJobProperties(
        @NotNull @Valid Transcode transcode,
        @NotNull @Valid Cleanup cleanup) {

    public FileJobProperties {
        if (transcode != null
                && cleanup != null
                && transcode.processTimeout() != null
                && cleanup.staleProcessingTimeout() != null
                && cleanup.staleProcessingTimeout().compareTo(transcode.processTimeout()) <= 0) {
            throw new IllegalArgumentException("卡死任务超时阈值必须严格大于单任务转码执行超时时间");
        }
    }

    public record Transcode(
            @NotBlank @Size(max = 64) String profile,
            @NotBlank String ffmpegPath,
            @NotBlank String ffprobePath,
            @NotBlank String workDir,
            @NotNull @Min(1) @Max(8) Integer concurrency,
            @NotNull Duration probeTimeout,
            @NotNull Duration processTimeout,
            @NotNull @Min(2) @Max(30) Integer segmentDurationSeconds,
            @NotBlank String preset,
            @NotNull @Min(16) @Max(35) Integer crf,
            @NotEmpty List<@NotNull @Valid VideoRendition> renditions) {

        public Transcode {
            if (probeTimeout != null && !probeTimeout.isPositive()) {
                throw new IllegalArgumentException("视频探测超时时间必须大于 0");
            }
            if (processTimeout != null && !processTimeout.isPositive()) {
                throw new IllegalArgumentException("转码执行超时时间必须大于 0");
            }
            if (renditions != null) {
                if (renditions.stream().map(VideoRendition::label).distinct().count() != renditions.size()) {
                    throw new IllegalArgumentException("转码清晰度标签不能重复");
                }
                if (renditions.stream().map(VideoRendition::height).distinct().count() != renditions.size()) {
                    throw new IllegalArgumentException("转码清晰度高度不能重复");
                }
                renditions = renditions.stream()
                        .sorted(Comparator.comparingInt(VideoRendition::height).reversed())
                        .toList();
            }
        }
    }

    public record VideoRendition(
            @NotBlank String label,
            @NotNull @Min(144) Integer height,
            @NotNull @Positive Integer videoBitrateKbps,
            @NotNull @Positive Integer audioBitrateKbps) {

        public VideoRendition {
            label = label == null ? null : label.strip().toUpperCase(Locale.ROOT);
            if (height != null && height % 2 != 0) {
                throw new IllegalArgumentException("清晰度目标高度必须为偶数");
            }
        }
    }

    public record Cleanup(
            @NotNull Boolean enabled,
            @NotBlank String cron,
            @NotNull Duration pendingDispatchTimeout,
            @NotNull Duration staleProcessingTimeout,
            @NotNull Duration deleteGracePeriod,
            @NotNull @Positive Integer batchSize) {

        public Cleanup {
            if (pendingDispatchTimeout != null && !pendingDispatchTimeout.isPositive()) {
                throw new IllegalArgumentException("待调度任务补偿投递阈值必须大于 0");
            }
            if (staleProcessingTimeout != null && !staleProcessingTimeout.isPositive()) {
                throw new IllegalArgumentException("卡死任务超时阈值必须大于 0");
            }
            if (deleteGracePeriod != null && !deleteGracePeriod.isPositive()) {
                throw new IllegalArgumentException("已删任务产物回收宽限期必须大于 0");
            }
        }
    }
}
