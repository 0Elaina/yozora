package com.nep.yozora.gateway.exception;

import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * 网关全局异常处理器，将未捕获异常统一转换为标准 JSON 响应
 * 优先级设为 -2，高于默认错误处理器以确保优先接管异常处理
 */
@Slf4j
@Component
@Order(-2)
@RequiredArgsConstructor
public class GatewayExceptionHandler implements ErrorWebExceptionHandler {
    private final JsonMapper jsonMapper;

    /**
     * 拦截网关层异常，记录分级日志并输出统一格式的 JSON 错误响应
     *
     * @param exchange 网关请求上下文
     * @param ex       捕获的异常对象
     * @return 异步响应写入结果
     */
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();
        // 响应已提交时不再写入，直接向上透传异常
        if (response.isCommitted()) {
            return Mono.error(ex);
        }

        // 提取请求标识与路径信息用于日志记录及响应头回写
        String requestId = TraceHeaders.normalizeOrGenerate(
                exchange.getRequest().getHeaders().getFirst(TraceHeaders.REQUEST_ID));
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getURI().getRawPath();

        // 解析状态码，仅对非 5xx 业务异常透出自定义错误信息，避免暴露服务端内部细节
        ApiCode apiCode = resolveApiCode(ex);
        String message = apiCode.message();
        if (ex instanceof BusinessException be && !apiCode.httpStatus().is5xxServerError()) {
            message = be.getMessage();
        }

        // 服务端 5xx 异常记录错误堆栈，客户端异常记录告警日志
        if (apiCode.httpStatus().is5xxServerError()) {
            log.error("[{} {}] [requestId={}] 网关服务端异常: code={}", method, path, requestId, apiCode.code(), ex);
        } else {
            log.warn("[{} {}] [requestId={}] 网关请求异常: code={}, message={}", method, path, requestId, apiCode.code(),
                    message);
        }

        // 设置 HTTP 状态码、JSON 媒体类型与请求 ID 响应头
        response.setStatusCode(apiCode.httpStatus());
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(TraceHeaders.REQUEST_ID, requestId);

        // 序列化统一错误响应体并写入响应缓冲区
        byte[] bytes = jsonMapper.writeValueAsBytes(
                ApiResponse.error(apiCode, message));
        return response.writeWith(Mono.fromSupplier(() -> response.bufferFactory().wrap(bytes)));
    }

    // 根据异常类型映射为对应的 ApiCode，未命中时回退为内部错误
    private ApiCode resolveApiCode(Throwable ex) {
        if (ex instanceof BusinessException be) {
            return be.getApiCode();
        }
        if (ex instanceof ResponseStatusException rse) {
            return mapHttpStatus(rse.getStatusCode().value());
        }
        if (ex instanceof HttpStatusCodeException hsce) {
            return mapHttpStatus(hsce.getStatusCode().value());
        }
        return ApiCode.INTERNAL_ERROR;
    }

    // 将 HTTP 状态码映射为统一的 ApiCode
    private ApiCode mapHttpStatus(int statusCode) {
        return switch (statusCode) {
            case 400 -> ApiCode.BAD_REQUEST;
            case 401 -> ApiCode.UNAUTHORIZED;
            case 403 -> ApiCode.FORBIDDEN;
            case 404 -> ApiCode.NOT_FOUND;
            case 405 -> ApiCode.METHOD_NOT_ALLOWED;
            case 409 -> ApiCode.CONFLICT;
            case 413 -> ApiCode.CONTENT_TOO_LARGE;
            case 415 -> ApiCode.UNSUPPORTED_MEDIA_TYPE;
            case 429 -> ApiCode.TOO_MANY_REQUESTS;
            case 503 -> ApiCode.SERVICE_UNAVAILABLE;
            default -> ApiCode.INTERNAL_ERROR;
        };
    }

}