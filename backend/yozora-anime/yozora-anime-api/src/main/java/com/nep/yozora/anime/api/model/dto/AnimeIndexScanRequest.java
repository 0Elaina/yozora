package com.nep.yozora.anime.api.model.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

/**
 * 内部游标扫描已上架番剧索引文档请求
 *
 * @param afterId 上一批最大番剧 ID（首次扫描传空，按主键升序推进）
 * @param limit   单批最大条数，默认 100，范围 1~200
 */
public record AnimeIndexScanRequest(
        @Positive(message = "游标 ID 必须大于 0") Long afterId,
        @Min(value = 1, message = "单批扫描条数不能小于 1")
        @Max(value = 200, message = "单批扫描条数不能超过 200") Integer limit) {

    public int resolvedLimit() {
        return limit != null ? limit : 100;
    }
}
