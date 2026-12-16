package com.nep.yozora.file.job.model.vo;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * 管理端文件处理任务结果多态视图接口
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = VideoHlsResultVO.class, name = "VIDEO_HLS")
})
public sealed interface FileJobResultVO permits VideoHlsResultVO {
}
