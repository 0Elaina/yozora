package com.nep.yozora.file.common.utils;

import java.util.Collection;
import java.util.Set;

import org.springframework.http.HttpStatus;

import software.amazon.awssdk.services.s3.model.S3Exception;

public final class S3ExceptionUtils {

    private static final String NO_SUCH_UPLOAD_CODE = "NoSuchUpload";

    private static final Set<String> PART_INCOMPLETE_ERROR_CODES = Set.of(
            "InvalidPart",
            "InvalidPartOrder",
            "EntityTooSmall",
            "EntityTooLarge");

    private S3ExceptionUtils() {
    }

    /**
     * 判断 S3 异常是否为资源不存在（HTTP 404）
     *
     * @param ex S3 异常对象
     * @return 为 404 时返回 true
     */
    public static boolean isNotFound(S3Exception ex) {
        return ex.statusCode() == HttpStatus.NOT_FOUND.value();
    }

    /**
     * 判断 S3 异常是否为前置条件失败（HTTP 412，如 ETag 不匹配）
     *
     * @param ex S3 异常对象
     * @return 为 412 时返回 true
     */
    public static boolean isPreconditionFailed(S3Exception ex) {
        return ex.statusCode() == HttpStatus.PRECONDITION_FAILED.value();
    }

    /**
     * 判断 S3 异常是否为字节范围不合法（HTTP 416，如空文件 Range 读取）
     *
     * @param ex S3 异常对象
     * @return 为 416 时返回 true
     */
    public static boolean isRangeNotSatisfiable(S3Exception ex) {
        return ex.statusCode() == HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value();
    }

    /**
     * 提取 S3 响应中的业务错误码
     *
     * @param ex S3 异常对象
     * @return AWS 错误码，缺失时返回 null
     */
    public static String extractErrorCode(S3Exception ex) {
        return ex.awsErrorDetails() != null ? ex.awsErrorDetails().errorCode() : null;
    }

    /**
     * 判断 S3 异常是否命中指定错误码
     *
     * @param ex        S3 异常对象
     * @param errorCode 目标错误码
     * @return 匹配时返回 true
     */
    public static boolean hasErrorCode(S3Exception ex, String errorCode) {
        return errorCode != null && errorCode.equals(extractErrorCode(ex));
    }

    /**
     * 判断 S3 异常是否命中给定错误码集合中的任意一项
     *
     * @param ex         S3 异常对象
     * @param errorCodes 目标错误码集合
     * @return 命中任意一项时返回 true
     */
    public static boolean hasAnyErrorCode(S3Exception ex, Collection<String> errorCodes) {
        String code = extractErrorCode(ex);
        return code != null && errorCodes != null && errorCodes.contains(code);
    }

    /**
     * 判断 S3 异常是否表示分片上传会话不存在（404 或 NoSuchUpload）
     *
     * @param ex S3 异常对象
     * @return 分片会话不存在时返回 true
     */
    public static boolean isNoSuchUpload(S3Exception ex) {
        return isNotFound(ex) || hasErrorCode(ex, NO_SUCH_UPLOAD_CODE);
    }

    /**
     * 判断 S3 异常是否表示分片清单不完整或分片大小/序号不合法
     *
     * @param ex S3 异常对象
     * @return 命中分片校验失败错误码时返回 true
     */
    public static boolean isPartIncomplete(S3Exception ex) {
        return hasAnyErrorCode(ex, PART_INCOMPLETE_ERROR_CODES);
    }
}
