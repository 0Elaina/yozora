package com.nep.yozora.file.api.constants;

import org.springframework.http.HttpStatus;

import com.nep.yozora.common.core.response.ApiCode;

/**
 * 文件服务领域错误码常量
 */
public final class FileApiCode {

    private FileApiCode() {
    }

    public static final ApiCode FILE_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "文件不存在");

    public static final ApiCode FILE_OBJECT_NOT_UPLOADED = new ApiCode(
            HttpStatus.CONFLICT, "FILE_OBJECT_NOT_UPLOADED", "文件尚未上传至对象存储");

    public static final ApiCode FILE_UPLOAD_EXPIRED = new ApiCode(
            HttpStatus.CONFLICT, "FILE_UPLOAD_EXPIRED", "上传凭证已过期，请重新申请");

    public static final ApiCode FILE_INVALID_STATUS = new ApiCode(
            HttpStatus.CONFLICT, "FILE_INVALID_STATUS", "当前文件状态不允许此操作");

    public static final ApiCode FILE_SIZE_EXCEEDED = new ApiCode(
            HttpStatus.CONTENT_TOO_LARGE, "FILE_SIZE_EXCEEDED", "文件大小超过限制");

    public static final ApiCode FILE_TYPE_NOT_SUPPORTED = new ApiCode(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FILE_TYPE_NOT_SUPPORTED", "不支持的文件类型");

    public static final ApiCode FILE_CONTENT_INVALID = new ApiCode(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "FILE_CONTENT_INVALID", "文件内容异常或与声明类型不符");

    public static final ApiCode FILE_STORAGE_UNAVAILABLE = new ApiCode(
            HttpStatus.SERVICE_UNAVAILABLE, "FILE_STORAGE_UNAVAILABLE", "对象存储服务暂不可用");

    public static final ApiCode FILE_UPLOAD_SESSION_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "FILE_UPLOAD_SESSION_NOT_FOUND", "分片上传会话不存在");

    public static final ApiCode FILE_PART_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "FILE_PART_INVALID", "分片参数不合法");

    public static final ApiCode FILE_PART_INCOMPLETE = new ApiCode(
            HttpStatus.CONFLICT, "FILE_PART_INCOMPLETE", "分片未完整上传或校验不匹配");

    public static final ApiCode FILE_JOB_NOT_FOUND = new ApiCode(
            HttpStatus.NOT_FOUND, "FILE_JOB_NOT_FOUND", "文件处理任务不存在");

    public static final ApiCode FILE_JOB_ALREADY_RUNNING = new ApiCode(
            HttpStatus.CONFLICT, "FILE_JOB_ALREADY_RUNNING", "该文件已有相同规格的处理任务正在进行");

    public static final ApiCode FILE_JOB_KEY_CONFLICT = new ApiCode(
            HttpStatus.CONFLICT, "FILE_JOB_KEY_CONFLICT", "幂等键已绑定其他处理任务参数");

    public static final ApiCode FILE_JOB_INVALID_STATUS = new ApiCode(
            HttpStatus.CONFLICT, "FILE_JOB_INVALID_STATUS", "当前任务状态不允许此操作");

    public static final ApiCode FILE_REMOTE_URL_INVALID = new ApiCode(
            HttpStatus.BAD_REQUEST, "FILE_REMOTE_URL_INVALID", "远程文件地址不合法或不在允许域名白名单内");

    public static final ApiCode FILE_REMOTE_FETCH_FAILED = new ApiCode(
            HttpStatus.BAD_GATEWAY, "FILE_REMOTE_FETCH_FAILED", "拉取远程文件失败");
}
