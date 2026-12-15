package com.nep.yozora.file.api.model.enums;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum FileJobType {

    VIDEO_HLS("hls", "video-hls");

    private final String outputDirPrefix;
    private final String routingSegment;
}
