package com.nep.yozora.file.multipart.model.enums;

/**
 * 分片上传会话状态
 */
public enum UploadSessionStatus {
    /**
     * 分片上传进行中
     */
    INITIATED,
    /**
     * 已合片校验并转正为文件资产
     */
    COMPLETED
}
