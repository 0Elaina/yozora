package com.nep.yozora.file.api.model.enums;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum FileCategory {

    IMAGE("images"),
    VIDEO("videos");

    private final String keyPrefix;
}
