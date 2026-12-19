package com.nep.yozora.common.core.utils;

import java.util.List;

import com.nep.yozora.common.core.response.ApiResponse;

/**
 * 统一响应体数据提取工具类
 */
public final class ResponseUtils {

    private ResponseUtils() {
    }

    public static <T> T getData(ApiResponse<T> response) {
        return response != null ? response.data() : null;
    }

    public static <T> T getDataOrDefault(ApiResponse<T> response, T defaultValue) {
        return response != null && response.data() != null ? response.data() : defaultValue;
    }

    public static <T> List<T> getListData(ApiResponse<List<T>> response) {
        return getDataOrDefault(response, List.of());
    }
}
