package com.nep.yozora.file.api.helper;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.common.core.response.ApiCode;
import com.nep.yozora.common.core.response.ApiResponse;
import com.nep.yozora.file.api.client.FileInternalClient;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
public class FileAssetHelper {
    private final FileInternalClient fileInternalClient;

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
}