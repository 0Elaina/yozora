package com.nep.yozora.common.mybatis.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Validated
@ConfigurationProperties(prefix = "yozora.mybatis")
public record YozoraMybatisProperties(
        @NotNull(message = "workerId 不能为空") @Min(value = 0, message = "workerId 必须在 0-31 之间") @Max(value = 31, message = "workerId 必须在 0-31之间") Long workerId,
        @NotNull(message = "datacenterId 不能为空") @Min(value = 0, message = "datacenterId 必须在 0-31 之间") @Max(value = 31, message = "datacenterId 必须在 0-31之间") Long datacenterId,
        @NotNull(message = "单页最大查询条数不能为空") @Positive(message = "单页最大查询条数必须大于 0") Long maxPageSize) {
}
