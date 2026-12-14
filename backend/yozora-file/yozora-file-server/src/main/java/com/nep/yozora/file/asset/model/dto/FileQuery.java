package com.nep.yozora.file.asset.model.dto;

import com.nep.yozora.common.core.request.PageQuery;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class FileQuery extends PageQuery {
    private FileStatus status;
    private FileCategory category;
    private FileVisibility visibility;
    private Long uploaderId;

    @Size(max = 100, message = "关键词长度不能超过 100 个字符")
    private String keyword;
}
