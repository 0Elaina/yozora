package com.nep.yozora.file.multipart.model.dto;

import java.util.List;

import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.common.storage.model.CompletedPartInput;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 确认合并分片上传请求参数
 */
public record CompleteMultipartUploadRequest(
        @NotEmpty(message = "已完成分片列表不能为空") @Size(max = 10000, message = "分片数量不能超过 10000") @Valid List<@NotNull(message = "分片项不能为空") CompletedPartItem> parts) {
    /**
     * 校验并按分片编号升序转换为合并分片所需的输入列表
     *
     * @param totalParts 会话预期的总分片数
     * @return 按分片编号有序排列的已完成分片输入列表
     */
    public List<CompletedPartInput> toCompleteParts(int totalParts) {
        // 校验提交的分片数量是否与会话总分片数一致
        if (parts.size() != totalParts) {
            throw new BusinessException(FileApiCode.FILE_PART_INCOMPLETE, "分片数量与会话总分片数不匹配");
        }

        // 按分片编号下标归位以校验完整性并保证升序排列
        CompletedPartInput[] ordered = new CompletedPartInput[totalParts];
        for (CompletedPartItem item : parts) {
            int partNumber = item.partNumber();
            // 校验分片编号范围是否合法
            if (partNumber < 1 || partNumber > totalParts) {
                throw new BusinessException(FileApiCode.FILE_PART_INVALID, "分片编号超出有效范围: " + partNumber);
            }

            // 校验是否存在重复的分片编号
            if (ordered[partNumber - 1] != null) {
                throw new BusinessException(FileApiCode.FILE_PART_INVALID, "存在重复的分片编号: " + partNumber);
            }

            // 去除 ETag 引号后校验非空并重新规范化为带双引号格式
            String cleanEtag = item.etag().replace("\"", "").strip();
            if (!StringUtils.hasText(cleanEtag)) {
                throw new BusinessException(FileApiCode.FILE_PART_INVALID, "分片 ETag 不能为空: partNumber=" + partNumber);
            }

            ordered[partNumber - 1] = new CompletedPartInput(partNumber, "\"" + cleanEtag + "\"");
        }
        return List.of(ordered);
    }
}
