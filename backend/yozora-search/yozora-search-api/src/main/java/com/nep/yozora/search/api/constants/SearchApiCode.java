package com.nep.yozora.search.api.constants;

import org.springframework.http.HttpStatus;

import com.nep.yozora.common.core.response.ApiCode;

/**
 * 搜索服务领域错误码常量
 */
public final class SearchApiCode {

    private SearchApiCode() {
    }

    public static final ApiCode SEARCH_REINDEX_IN_PROGRESS = new ApiCode(
            HttpStatus.CONFLICT, "SEARCH_REINDEX_IN_PROGRESS", "番剧索引全量重建任务正在执行中，请勿重复触发");

    public static final ApiCode SEARCH_ENGINE_UNAVAILABLE = new ApiCode(
            HttpStatus.SERVICE_UNAVAILABLE, "SEARCH_ENGINE_UNAVAILABLE", "搜索引擎暂不可用，请稍后重试");
}
