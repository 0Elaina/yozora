package com.nep.yozora.common.core.exception;

import com.nep.yozora.common.core.response.ApiCode;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {
    private final ApiCode apiCode;

    public BusinessException(ApiCode apiCode, String message) {
        super(message);
        this.apiCode = apiCode;
    }

    public BusinessException(ApiCode apiCode) {
        super(apiCode.message());
        this.apiCode = apiCode;
    }

    public BusinessException(ApiCode apiCode, String message, Throwable cause) {
        super(message, cause);
        this.apiCode = apiCode;
    }
}
