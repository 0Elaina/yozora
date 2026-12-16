package com.nep.yozora.file.job.transcode;

import lombok.Builder;

@Builder
public record VideoProbeMetadata(
        int videoStreamIndex,
        Integer audioStreamIndex,
        int width,
        int height,
        int durationSeconds) {

    public boolean hasAudio() {
        return audioStreamIndex != null;
    }
}
