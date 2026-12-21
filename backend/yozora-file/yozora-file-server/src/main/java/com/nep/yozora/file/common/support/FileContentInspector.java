package com.nep.yozora.file.common.support;

import org.apache.tika.Tika;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.ObjectStorageService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 文件内容嗅探与校验器
 * 通过读取存储对象头部字节识别真实文件类型并校验是否符合预期
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FileContentInspector {
    private final ObjectStorageService objectStorageService;
    private final Tika tika = new Tika();

    /**
     * 用于魔数嗅探的头部最大读取字节数
     */
    private static final int HEADER_INSPECT_BYTES = 4096;

    /**
     * 嗅探存储对象真实文件类型并校验是否与预期一致
     *
     * @param bucket       存储桶名称
     * @param objectKey    对象键
     * @param expectedType 预期文件类型
     * @param expectedEtag 预期对象 ETag（用于防读取期间并发覆盖）
     * @return 校验通过的真实文件类型
     */
    public FileType inspectAndVerify(String bucket, String objectKey, FileType expectedType, String expectedEtag) {
        // 仅拉取文件开头指定字节用于内容识别
        byte[] headerBytes = objectStorageService.readObjectPrefix(
                bucket,
                objectKey,
                HEADER_INSPECT_BYTES,
                expectedEtag);
        if (headerBytes.length == 0) {
            log.warn("文件头部字节为空，无法通过魔数校验: bucket={}, objectKey={}", bucket, objectKey);
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "上传文件内容为空或格式不受支持");
        }

        // 基于 Tika 魔数识别真实 MIME 类型并按容器兼容集合校验
        String detectedMime = tika.detect(headerBytes);
        if (!expectedType.matchesDetectedMime(detectedMime)) {
            log.warn("文件真实类型校验未通过: bucket={}, objectKey={}, expected={}, detected={}", bucket, objectKey,
                    expectedType.getMimeType(), detectedMime);
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID);
        }

        return expectedType;
    }

    /**
     * 对内存字节执行魔数识别并校验是否归属期望的文件大类
     *
     * @param content          文件字节内容
     * @param expectedCategory 期望文件大类
     * @return 识别出的标准文件类型
     */
    public FileType detectAndVerify(byte[] content, FileCategory expectedCategory) {
        if (content == null || content.length == 0) {
            throw new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "文件内容为空或格式不受支持");
        }
        int inspectLength = Math.min(content.length, HEADER_INSPECT_BYTES);
        byte[] prefix = inspectLength == content.length
                ? content
                : java.util.Arrays.copyOf(content, inspectLength);
        String detectedMime = tika.detect(prefix);
        FileType detectedType = FileType.findByMime(detectedMime)
                .filter(type -> type.getCategory() == expectedCategory)
                .orElseThrow(() -> {
                    log.warn("内存字节魔数识别不满足期望分类: expectedCategory={}, detectedMime={}",
                            expectedCategory, detectedMime);
                    return new BusinessException(FileApiCode.FILE_CONTENT_INVALID, "远程文件内容与允许的格式不符");
                });
        return detectedType;
    }
}