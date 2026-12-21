package com.nep.yozora.file.asset.service;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.dto.FileRemoteImportRequest;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.asset.support.RemoteFileFetcher;
import com.nep.yozora.file.common.enums.FileType;
import com.nep.yozora.file.common.storage.ObjectStorageService;
import com.nep.yozora.file.common.support.FileContentInspector;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 内部远程 URL 文件转存服务
 * 下载白名单远程图片、魔数嗅探校验、写入对象存储并落库待认领文件资产记录
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileRemoteImportService {

    private final RemoteFileFetcher remoteFileFetcher;
    private final FileContentInspector fileContentInspector;
    private final ObjectStorageService objectStorageService;
    private final FileAssetService fileAssetService;
    private final FileProperties fileProperties;

    /**
     * 从远程 URL 安全拉取文件并转存至对象存储
     *
     * @param request 远程 URL 转存请求
     * @return 转存可用但尚未认领的文件元数据（等待上游通过 batch-claim 认领）
     */
    public FileObjectDTO importFromUrl(FileRemoteImportRequest request) {
        if (request.category() != FileCategory.IMAGE) {
            throw new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED, "远程 URL 转存当前仅支持图片文件");
        }

        RemoteFileFetcher.RemoteFetchResult fetched = remoteFileFetcher.fetch(request.url());
        FileType detectedType = fileContentInspector.detectAndVerify(fetched.content(), request.category());

        OffsetDateTime now = TimeUtils.utcNow();
        String bucket = fileProperties.storage().resolveBucket(request.visibility());
        String objectKey = ObjectKeyUtils.generateObjectKey(detectedType, now);
        String originalName = resolveOriginalName(request.originalName(), fetched.filename(), detectedType);

        String etag = objectStorageService.putObject(bucket, objectKey, detectedType.getMimeType(), fetched.content());

        FileObject fileObject = new FileObject();
        fileObject.setCategory(detectedType.getCategory());
        fileObject.setVisibility(request.visibility());
        fileObject.setBucket(bucket);
        fileObject.setObjectKey(objectKey);
        fileObject.setOriginalName(originalName);
        fileObject.setContentType(detectedType.getMimeType());
        fileObject.setFileSize((long) fetched.content().length);
        fileObject.setEtag(etag);
        fileObject.setStatus(FileStatus.AVAILABLE);
        fileObject.setUploaderId(request.uploaderId());
        fileObject.setUploaderType(request.uploaderType());

        try {
            fileAssetService.createFile(fileObject);
        } catch (RuntimeException ex) {
            objectStorageService.deleteObjectQuietly(bucket, objectKey);
            throw ex;
        }

        String accessUrl = objectStorageService.resolveAccessUrl(
                fileObject.getStatus(),
                fileObject.getVisibility(),
                fileObject.getBucket(),
                fileObject.getObjectKey(),
                false);
        log.info("内部远程图片转存完成: fileId={}, bucket={}, objectKey={}, size={}",
                fileObject.getId(), bucket, objectKey, fileObject.getFileSize());
        return fileObject.toDTO(accessUrl);
    }

    private String resolveOriginalName(String preferredName, String fetchedName, FileType detectedType) {
        String candidate = StringUtils.hasText(preferredName) ? preferredName : fetchedName;
        if (StringUtils.hasText(candidate)) {
            String cleaned = ObjectKeyUtils.sanitizeOriginalName(candidate);
            if (cleaned.length() > 255) {
                cleaned = cleaned.substring(0, 255);
            }
            return cleaned;
        }
        return "remote-import." + detectedType.getExtension();
    }
}
