package com.nep.yozora.common.core.response;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(
        String code,
        String message,
        T data,
        List<FieldError> errors) {

    public record FieldError(
            String field,
            String message) {
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<T>(
                ApiCode.SUCCESS.code(),
                ApiCode.SUCCESS.message(),
                data,
                null);
    }

    public static ApiResponse<Void> success() {
        return success(null);
    }

    public static ApiResponse<Void> error(ApiCode apiCode, String message, List<FieldError> errors) {
        return new ApiResponse<Void>(
                apiCode.code(),
                message,
                null,
                errors);
    }

    public static ApiResponse<Void> error(ApiCode apiCode, List<FieldError> errors) {
        return new ApiResponse<Void>(
                apiCode.code(),
                apiCode.message(),
                null,
                errors);
    }

    public static ApiResponse<Void> error(ApiCode apiCode, String message) {
        return new ApiResponse<Void>(
                apiCode.code(),
                message,
                null,
                null);
    }

    public static ApiResponse<Void> error(ApiCode apiCode) {
        return new ApiResponse<Void>(
                apiCode.code(),
                apiCode.message(),
                null,
                null);
    }
}
