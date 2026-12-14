package com.nep.yozora.file.multipart.model.entity;

import java.time.OffsetDateTime;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.nep.yozora.common.core.context.AccountType;
import com.nep.yozora.common.core.context.AuthAccount;
import com.nep.yozora.file.api.model.enums.FileCategory;
import com.nep.yozora.file.api.model.enums.FileVisibility;
import com.nep.yozora.file.multipart.model.enums.UploadSessionStatus;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("file_upload_sessions")
public class FileUploadSession {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private FileCategory category;
    private FileVisibility visibility;
    private String bucket;
    private String objectKey;
    private String originalName;
    private String contentType;
    private Long fileSize;
    private Integer partSize;
    private Integer totalParts;
    private String s3UploadId;
    private UploadSessionStatus status;
    private Long fileId;
    private Long uploaderId;
    private AccountType uploaderType;
    private OffsetDateTime expiresAt;

    @TableField(fill = FieldFill.INSERT)
    private OffsetDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private OffsetDateTime updatedAt;

    public boolean isOwnedBy(AuthAccount authAccount) {
        return authAccount != null
                && authAccount.accountId().equals(uploaderId)
                && authAccount.accountType() == uploaderType;
    }

    public boolean isExpired(OffsetDateTime now) {
        return expiresAt != null && expiresAt.isBefore(now);
    }
}
