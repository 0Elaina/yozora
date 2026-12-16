package com.nep.yozora.file.api.model.dto;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = VideoHlsResultDTO.class, name = "VIDEO_HLS")
})
public sealed interface FileJobResult permits VideoHlsResultDTO {

}
