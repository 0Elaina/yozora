package com.nep.yozora.file.common.process;

import lombok.Builder;

@Builder
public record CommandResult(
        int exitCode,
        String stdout,
        String stderr) {

    public boolean isSuccess() {
        return exitCode == 0;
    }
}
