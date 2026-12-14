package com.nep.yozora.file.api.helper;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.client.FileInternalClient;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileBatchClaimRequest;
import com.nep.yozora.file.api.model.dto.FileBatchDeleteRequest;
import com.nep.yozora.file.api.model.dto.FileClaimItem;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class FileAssetHelper {
    private final FileInternalClient fileInternalClient;

    private static final int MAX_BATCH_CLAIM_SIZE = 100;
    private static final int MAX_BATCH_DELETE_SIZE = 200;

    /**
     * 批量校验并原子认领文件资产（任意一项不符合条件时整体拒绝）
     *
     * @param items       待认领文件项列表
     * @param invalidCode 任意文件不存在或不满足认领条件时抛出的业务错误码
     * @return 按文件 ID 映射的已认领文件对象集合
     */
    public Map<Long, FileObjectDTO> claimAssets(List<FileClaimItem> items, ApiCode invalidCode) {
        if (items == null || items.isEmpty()) {
            return Map.of();
        }
        if (items.size() > MAX_BATCH_CLAIM_SIZE) {
            throw new BusinessException(ApiCode.BAD_REQUEST, "单次最多认领 " + MAX_BATCH_CLAIM_SIZE + " 个文件");
        }
        for (FileClaimItem item : items) {
            if (item == null || item.fileId() == null) {
                throw new BusinessException(invalidCode);
            }
        }

        ApiResponse<List<FileObjectDTO>> response;
        try {
            response = fileInternalClient.batchClaimFiles(new FileBatchClaimRequest(items));
        } catch (BusinessException ex) {
            String code = ex.getApiCode().code();
            if (FileApiCode.FILE_NOT_FOUND.code().equals(code)
                    || FileApiCode.FILE_INVALID_STATUS.code().equals(code)) {
                throw new BusinessException(invalidCode);
            }
            throw ex;
        } catch (FeignException ex) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件服务暂不可用, 请稍后重试", ex);
        }

        List<FileObjectDTO> files = response != null ? response.data() : null;
        if (files == null) {
            throw new BusinessException(invalidCode);
        }

        Map<Long, FileObjectDTO> fileMap = files.stream()
                .collect(Collectors.toMap(FileObjectDTO::id, Function.identity(), (first, second) -> first));
        for (FileClaimItem item : items) {
            FileObjectDTO file = fileMap.get(item.fileId());
            if (file == null || !file.isAvailable() || !StringUtils.hasText(file.objectKey())) {
                throw new BusinessException(invalidCode);
            }
            if (item.visibility() == FileVisibility.PUBLIC && !StringUtils.hasText(file.url())) {
                throw new BusinessException(invalidCode);
            }
        }
        return Map.copyOf(fileMap);
    }

    /**
     * 校验并原子认领单个公开文件资产
     *
     * @param fileId      文件 ID
     * @param category    期望的文件分类
     * @param invalidCode 文件无效时抛出的业务错误码
     * @return 认领成功的文件对象信息
     */
    public FileObjectDTO claimPublicAsset(Long fileId, FileCategory category, ApiCode invalidCode) {
        return claimSingleAsset(FileClaimItem.publicAsset(fileId, category), invalidCode);
    }

    /**
     * 校验上传者归属并原子认领单个公开文件资产
     *
     * @param fileId       文件 ID
     * @param category     期望的文件分类
     * @param uploaderId   期望的上传者账号 ID
     * @param uploaderType 期望的上传者账号类型
     * @param invalidCode  文件无效或归属不符时抛出的业务错误码
     * @return 认领成功的文件对象信息
     */
    public FileObjectDTO claimPublicAsset(
            Long fileId,
            FileCategory category,
            Long uploaderId,
            AccountType uploaderType,
            ApiCode invalidCode) {
        return claimSingleAsset(FileClaimItem.publicAsset(fileId, category, uploaderId, uploaderType), invalidCode);
    }

    /**
     * 校验并原子认领单个私有文件资产
     *
     * @param fileId      文件 ID
     * @param category    期望的文件分类
     * @param invalidCode 文件无效时抛出的业务错误码
     * @return 认领成功的文件对象信息
     */
    public FileObjectDTO claimPrivateAsset(Long fileId, FileCategory category, ApiCode invalidCode) {
        return claimSingleAsset(FileClaimItem.privateAsset(fileId, category), invalidCode);
    }

    private FileObjectDTO claimSingleAsset(FileClaimItem item, ApiCode invalidCode) {
        if (item.fileId() == null) {
            throw new BusinessException(invalidCode);
        }
        FileObjectDTO file = claimAssets(List.of(item), invalidCode).get(item.fileId());
        if (file == null) {
            throw new BusinessException(invalidCode);
        }
        return file;
    }

    /**
     * 获取并校验可用的公开文件资源
     *
     * @param fileId      文件ID
     * @param category    期望的文件分类
     * @param invalidCode 文件不存在或不符合公开资源条件时抛出的业务错误码
     * @return 校验通过的文件对象信息
     * @throws BusinessException 文件无效、不存在或文件服务不可用时抛出
     */
    public FileObjectDTO requirePublicAsset(Long fileId, FileCategory category, ApiCode invalidCode) {
        ApiResponse<FileObjectDTO> response;
        try {
            // 远程查询文件元数据
            response = fileInternalClient.getFile(fileId);
        } catch (BusinessException ex) {
            // 文件不存在时转换为调用方指定的业务错误码
            if (FileApiCode.FILE_NOT_FOUND.code().equals(ex.getApiCode().code())) {
                throw new BusinessException(invalidCode);
            }
            throw ex;
        } catch (FeignException ex) {
            throw new BusinessException(ApiCode.SERVICE_UNAVAILABLE, "文件服务暂不可用, 请稍后重试", ex);
        }

        // 校验文件是否存在且符合指定分类的公开可用条件
        FileObjectDTO file = response != null ? response.data() : null;
        if (file == null || !file.isAvailablePublicAsset(category)) {
            throw new BusinessException(invalidCode);
        }
        return file;
    }

    /**
     * 静默删除指定文件
     * 删除失败时仅记录警告日志，不向上抛出异常
     *
     * @param fileId 文件ID
     */
    public void deleteQuietly(Long fileId) {
        if (fileId == null) {
            return;
        }
        try {
            fileInternalClient.deleteFile(fileId);
        } catch (Exception ex) {
            // 吞掉异常避免影响主业务流程
            log.warn("静默删除文件失败: fileId={}", fileId, ex);
        }
    }

    /**
     * 静默批量删除文件
     *
     * @param fileIds 文件 ID 集合
     */
    public void deleteAllQuietly(Collection<Long> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            return;
        }

        // 过滤空值并对文件 ID 去重
        List<Long> distinctIds = fileIds.stream().filter(Objects::nonNull).distinct().toList();
        if (distinctIds.isEmpty()) {
            return;
        }

        // 按批次分片静默调用批量删除接口
        for (int i = 0; i < distinctIds.size(); i += MAX_BATCH_DELETE_SIZE) {
            List<Long> chunk = distinctIds.subList(i, Math.min(i + MAX_BATCH_DELETE_SIZE, distinctIds.size()));
            try {
                fileInternalClient.batchDeleteFiles(new FileBatchDeleteRequest(chunk));
            } catch (Exception ex) {
                log.warn("静默批量删除文件失败: count={}", chunk.size(), ex);
            }
        }
    }
}