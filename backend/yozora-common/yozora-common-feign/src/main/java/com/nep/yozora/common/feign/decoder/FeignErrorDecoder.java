package com.nep.yozora.common.feign.decoder;

import java.io.IOException;
import java.io.InputStream;

import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;

import feign.Response;
import feign.codec.ErrorDecoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Feign 错误解码器
 * 尝试将下游返回的统一错误响应解析为业务异常
 */
@Slf4j
@RequiredArgsConstructor
public class FeignErrorDecoder implements feign.codec.ErrorDecoder {
    private final JsonMapper jsonMapper;
    private final ErrorDecoder defaultDecoder = new ErrorDecoder.Default();

    /**
     * 解码 Feign 错误响应
     *
     * @param methodKey 调用方法标识
     * @param response  下游错误响应
     * @return 转换后的异常对象
     */
    @Override
    public Exception decode(String methodKey, Response response) {
        Response fallbackResponse = response;

        // 解析 HTTP 状态码，无法识别时默认按服务端异常处理
        HttpStatus resolved = HttpStatus.resolve(response.status());
        HttpStatus httpStatus = resolved != null ? resolved : HttpStatus.INTERNAL_SERVER_ERROR;

        // 尝试将响应体反序列化为统一响应结构
        if (response.body() != null) {
            try (InputStream bodyStream = response.body().asInputStream()) {
                byte[] bodyBytes = bodyStream.readAllBytes();
                fallbackResponse = response.toBuilder()
                        .body(bodyBytes)
                        .build();

                if (bodyBytes.length > 0) {
                    ApiResponse<?> errorBody = jsonMapper.readValue(bodyBytes, ApiResponse.class);
                    if (errorBody != null && StringUtils.hasText(errorBody.code())) {
                        String message = StringUtils.hasText(errorBody.message())
                                ? errorBody.message()
                                : httpStatus.getReasonPhrase();
                        ApiCode apiCode = new ApiCode(httpStatus, errorBody.code(), message);

                        if (httpStatus.is5xxServerError()) {
                            log.error("Feign 下游服务端异常: methodKey={}, status={}, code={}, message={}", methodKey,
                                    httpStatus.value(), apiCode.code(), message);
                        } else {
                            log.warn("Feign 下游业务异常: methodKey={}, status={}, code={}, message={}", methodKey,
                                    httpStatus.value(), apiCode.code(), message);
                        }

                        return new BusinessException(apiCode, message);
                    }
                }
            } catch (IOException | JacksonException ex) {
                log.warn("解析 Feign 下游错误响应失败，回退默认解码器: methodKey={}, status={}", methodKey, response.status(), ex);
            }
        }

        // 服务不可用时直接返回对应业务异常
        if (httpStatus == HttpStatus.SERVICE_UNAVAILABLE) {
            return new BusinessException(ApiCode.SERVICE_UNAVAILABLE);
        }

        // 无法解析时回退至默认解码器
        return defaultDecoder.decode(methodKey, fallbackResponse);
    }

}