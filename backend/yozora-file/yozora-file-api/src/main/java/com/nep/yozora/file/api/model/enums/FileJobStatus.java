package com.nep.yozora.file.api.model.enums;

public enum FileJobStatus {
    PENDING,
    PROCESSING,
    SUCCEEDED,
    FAILED;

    public boolean isActive() {
        return this == PENDING || this == PROCESSING;
    }

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED;
    }
}
