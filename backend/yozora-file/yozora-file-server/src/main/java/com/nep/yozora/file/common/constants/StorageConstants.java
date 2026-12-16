package com.nep.yozora.file.common.constants;

/**
 * 对象存储协议与底层传输常量
 */
public final class StorageConstants {

    private StorageConstants() {
    }

    public static final String STORAGE_UPLOAD_EXECUTOR = "storageUploadExecutor";

    public static final String STORAGE_UPLOAD_THREAD_PREFIX = "s3-upload-";

    public static final int STORAGE_UPLOAD_AWAIT_SECONDS = 30;

    public static final int S3_MAX_BATCH_DELETE_KEYS = 1000;

    public static final int S3_LIST_PAGE_SIZE = 1000;
}
