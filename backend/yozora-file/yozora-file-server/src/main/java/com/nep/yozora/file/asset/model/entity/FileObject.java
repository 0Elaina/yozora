package com.nep.yozora.file.asset.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.file.api.model.dto.FileObjectDTO;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.FileVisibility;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("file_objects")
public class FileObject {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private FileCategory category;
    private FileVisibility visibility;
    private String bucket;
    private String objectKey;
    private String originalName;
    private String contentType;
    private Long fileSize;
    private String etag;
    private FileStatus status;
    private Long uploaderId;
    private AccountType uploaderType;

    private OffsetDateTime expiresAt;
    private OffsetDateTime boundAt;
    private OffsetDateTime deletedAt;

    /**
     * 底层对象物理清理时间（UTC）
     */
    private OffsetDateTime purgedAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public FileObjectDTO toDTO(String url) {
        return FileObjectDTO.builder()
                .id(id)
                .category(category)
                .visibility(visibility)
                .objectKey(objectKey)
                .url(url)
                .originalName(originalName)
                .contentType(contentType)
                .fileSize(fileSize)
                .status(status)
                .uploaderId(uploaderId)
                .uploaderType(uploaderType)
                .createdAt(createdAt)
                .build();
    }
}
