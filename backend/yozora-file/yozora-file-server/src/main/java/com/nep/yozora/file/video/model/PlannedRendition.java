package com.nep.yozora.file.video.model;

import lombok.Builder;

@Builder
public record PlannedRendition(
        String label,
        String dirName,
        int width,
        int height,
        int videoBitrateKbps,
        Integer audioBitrateKbps) {

    public String playlistRelativePath() {
        return dirName + "/index.m3u8";
    }
}
