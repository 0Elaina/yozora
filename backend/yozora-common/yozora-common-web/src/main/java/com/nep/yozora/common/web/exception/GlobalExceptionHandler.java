package com.nep.yozora.common.web.exception;

import java.util.ArrayList;
import java.util.List;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.StringUtils;
import org.springframework.validation.BindException;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

/**
 * 全局异常处理器
 * 统一捕获并转换业务异常与参数校验异常为标准响应结构
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler {

    /** 默认参数校验失败提示文案 */
    private static final String DEFAULT_VALIDATION_MESSAGE = "参数不合法";

    /**
     * 处理自定义业务异常
     *
     * @param ex      业务异常实例
     * @param request 当前请求对象
     * @return 标准错误响应实体
     */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException ex, HttpServletRequest request) {
        ApiCode apiCode = ex.getApiCode();
        // 服务端异常记录完整堆栈并隐藏内部错误细节
        if (apiCode.httpStatus().is5xxServerError()) {
            log.error("[{} {}] Business server error: code={}, message={}", request.getMethod(),
                    request.getRequestURI(), apiCode.code(), ex.getMessage(), ex);
            return build(apiCode, apiCode.message(), null);
        }
        // 根据是否存在根因异常决定是否输出堆栈信息
        if (ex.getCause() != null) {
            log.warn("[{} {}] Business error: code={}, message={}", request.getMethod(), request.getRequestURI(),
                    apiCode.code(), ex.getMessage(), ex);
        } else {
            log.warn("[{} {}] Business error: code={}, message={}", request.getMethod(), request.getRequestURI(),
                    apiCode.code(), ex.getMessage());
        }
        return build(apiCode, ex.getMessage(), null);
    }

    /**
     * 处理参数绑定及对象校验异常
     *
     * @param ex      绑定异常实例
     * @param request 当前请求对象
     * @return 包含字段错误明细的响应实体
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBindException(BindException ex, HttpServletRequest request) {
        List<ApiResponse.FieldError> fieldErrors = new ArrayList<>();
        collectBindingErrors(ex, fieldErrors);
        log.warn("[{} {}] Validation failed (bind): count={}", request.getMethod(), request.getRequestURI(),
                fieldErrors.size());
        return build(ApiCode.VALIDATION_FAILED, ApiCode.VALIDATION_FAILED.message(), fieldErrors);
    }

    /**
     * 处理控制器方法级别的参数校验异常
     *
     * @param ex      方法校验异常实例
     * @param request 当前请求对象
     * @return 包含字段错误明细的响应实体
     */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpServletRequest request) {
        List<ApiResponse.FieldError> fieldErrors = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            // 区分复杂对象校验错误与单参数校验错误
            if (result instanceof ParameterErrors pe) {
                collectBindingErrors(pe, fieldErrors);
            } else {
                String rawName = result.getMethodParameter().getParameterName();
                String paramName = !StringUtils.hasText(rawName) ? "param" : rawName;
                for (MessageSourceResolvable err : result.getResolvableErrors()) {
                    fieldErrors.add(new ApiResponse.FieldError(paramName, safeMessage(err.getDefaultMessage())));
                }
            }
        }
        log.warn("[{} {}] Validation failed (handler method): count={}", request.getMethod(), request.getRequestURI(),
                fieldErrors.size());
        return build(ApiCode.VALIDATION_FAILED, ApiCode.VALIDATION_FAILED.message(), fieldErrors);
    }

    /**
     * 处理方法或服务层触发的约束校验异常
     *
     * @param ex      约束校验异常实例
     * @param request 当前请求对象
     * @return 包含字段错误明细的响应实体
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleConstraintViolationException(ConstraintViolationException ex,
            HttpServletRequest request) {
        List<ApiResponse.FieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(v -> new ApiResponse.FieldError(
                        extractFieldName(v.getPropertyPath().toString()),
                        safeMessage(v.getMessage())))
                .toList();
        log.warn("[{} {}] Validation failed (constraint): count={}", request.getMethod(), request.getRequestURI(),
                fieldErrors.size());
        return build(ApiCode.VALIDATION_FAILED, ApiCode.VALIDATION_FAILED.message(), fieldErrors);
    }

    /**
     * 处理缺少请求参数、请求头、参数类型不匹配或请求体解析失败等客户端错误
     *
     * @param ex      请求异常实例
     * @param request 当前请求对象
     * @return 标准错误响应实体
     */
    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MissingRequestHeaderException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleBadRequestExceptions(Exception ex, HttpServletRequest request) {
        String message = switch (ex) {
            case MissingServletRequestParameterException e -> "缺少必填请求参数: " + e.getParameterName();
            case MissingRequestHeaderException e -> "缺少必填请求头: " + e.getHeaderName();
            case MethodArgumentTypeMismatchException e -> "参数类型不匹配: " + e.getName();
            case HttpMessageNotReadableException ignored -> "请求体格式错误或字段类型不合法";
            default -> ApiCode.BAD_REQUEST.message();
        };
        log.warn("[{} {}] Bad request: {}", request.getMethod(), request.getRequestURI(), message);
        return build(ApiCode.BAD_REQUEST, message, null);
    }

    /**
     * 处理未知路由或静态资源不存在异常
     *
     * @param ex      资源不存在异常实例
     * @param request 当前请求对象
     * @return 404 标准错误响应实体
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResourceFoundException(NoResourceFoundException ex,
            HttpServletRequest request) {
        log.warn("[{} {}] Resource not found", request.getMethod(), request.getRequestURI());
        return build(ApiCode.NOT_FOUND, ApiCode.NOT_FOUND.message(), null);
    }

    /**
     * 处理不支持的 HTTP 请求方法异常
     *
     * @param ex      请求方法不支持异常实例
     * @param request 当前请求对象
     * @return 405 标准错误响应实体
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupportedException(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        log.warn("[{} {}] Method not allowed", request.getMethod(), request.getRequestURI());
        return build(ApiCode.METHOD_NOT_ALLOWED, ApiCode.METHOD_NOT_ALLOWED.message(), null);
    }

    /**
     * 处理不支持的媒体类型异常
     *
     * @param ex      媒体类型不支持异常实例
     * @param request 当前请求对象
     * @return 415 标准错误响应实体
     */
    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaTypeNotSupportedException(
            HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        log.warn("[{} {}] Unsupported media type: {}", request.getMethod(), request.getRequestURI(),
                ex.getContentType());
        return build(ApiCode.UNSUPPORTED_MEDIA_TYPE, ApiCode.UNSUPPORTED_MEDIA_TYPE.message(), null);
    }

    /**
     * 处理上传文件超过大小限制异常
     *
     * @param ex      上传超限异常实例
     * @param request 当前请求对象
     * @return 413 标准错误响应实体
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceededException(
            MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("[{} {}] Upload size exceeded: max={}", request.getMethod(), request.getRequestURI(),
                ex.getMaxUploadSize());
        return build(ApiCode.CONTENT_TOO_LARGE, ApiCode.CONTENT_TOO_LARGE.message(), null);
    }

    /**
     * 兜底处理未预期的系统异常
     *
     * @param ex      异常实例
     * @param request 当前请求对象
     * @return 500 标准错误响应实体
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnhandledException(Exception ex, HttpServletRequest request) {
        log.error("[{} {}] Unhandled exception", request.getMethod(), request.getRequestURI(), ex);
        return build(ApiCode.INTERNAL_ERROR, ApiCode.INTERNAL_ERROR.message(), null);
    }

    /**
     * 构建统一错误响应实体
     *
     * @param apiCode 业务状态码
     * @param message 错误提示信息
     * @param errors  字段校验错误列表
     * @return 封装后的响应实体
     */
    private ResponseEntity<ApiResponse<Void>> build(ApiCode apiCode, String message,
            List<ApiResponse.FieldError> errors) {
        return ResponseEntity.status(apiCode.httpStatus())
                .body(ApiResponse.error(apiCode, message, errors));
    }

    /**
     * 从属性路径中提取末尾字段名
     *
     * @param propertyPath 完整属性路径
     * @return 提取后的字段名
     */
    private String extractFieldName(String propertyPath) {
        if (!StringUtils.hasText(propertyPath)) {
            return "unknown";
        }
        // 截取最后一个点号之后的子串作为字段名
        int lastDot = propertyPath.lastIndexOf('.');
        if (lastDot >= 0 && lastDot < propertyPath.length() - 1) {
            return propertyPath.substring(lastDot + 1);
        }
        return propertyPath;
    }

    /**
     * 获取兜底校验提示文案
     *
     * @param message 原始提示信息
     * @return 非空的提示信息
     */
    private String safeMessage(String message) {
        return !StringUtils.hasText(message) ? DEFAULT_VALIDATION_MESSAGE : message;
    }

    /**
     * 收集字段级与对象级绑定校验错误
     *
     * @param source 校验错误源
     * @param target 目标错误列表
     */
    private void collectBindingErrors(Errors source, List<ApiResponse.FieldError> target) {
        // 收集字段级别错误
        for (FieldError fe : source.getFieldErrors()) {
            target.add(new ApiResponse.FieldError(fe.getField(), safeMessage(fe.getDefaultMessage())));
        }
        // 收集类级别全局错误
        for (ObjectError oe : source.getGlobalErrors()) {
            target.add(new ApiResponse.FieldError(oe.getObjectName(), safeMessage(oe.getDefaultMessage())));
        }
    }
}