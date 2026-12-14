package com.nep.yozora.file.common.enums;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.util.InvalidMimeTypeException;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.exception.BusinessException;
import com.nep.yozora.file.api.constants.FileApiCode;
import com.nep.yozora.file.api.model.enums.FileCategory;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 支持的文件类型枚举
 * 定义标准 MIME 类型、默认扩展名、文件分类及兼容的扩展名与 MIME 集合
 */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public enum FileType {

    JPEG("image/jpeg", "jpg", FileCategory.IMAGE,
            Set.of("jpg", "jpeg"), Set.of("image/jpg", "image/jpeg"), Set.of("image/jpeg")),
    PNG("image/png", "png", FileCategory.IMAGE,
            Set.of("png"), Set.of("image/png"), Set.of("image/png")),
    WEBP("image/webp", "webp", FileCategory.IMAGE,
            Set.of("webp"), Set.of("image/webp"), Set.of("image/webp")),
    MP4("video/mp4", "mp4", FileCategory.VIDEO,
            Set.of("mp4", "m4v"), Set.of("video/mp4", "video/x-m4v"),
            Set.of("video/mp4", "video/x-m4v", "video/quicktime")),
    MKV("video/x-matroska", "mkv", FileCategory.VIDEO,
            Set.of("mkv"), Set.of("video/x-matroska", "application/x-matroska"),
            Set.of("video/x-matroska", "application/x-matroska")),
    WEBM("video/webm", "webm", FileCategory.VIDEO,
            Set.of("webm"), Set.of("video/webm"),
            Set.of("video/webm", "application/x-matroska", "video/x-matroska")),
    MOV("video/quicktime", "mov", FileCategory.VIDEO,
            Set.of("mov"), Set.of("video/quicktime"),
            Set.of("video/quicktime", "video/mp4"));

    private final String mimeType;
    private final String extension;
    private final FileCategory category;
    private final Set<String> acceptedExtensions;
    private final Set<String> acceptedMimeTypes;
    private final Set<String> detectedMimeTypes;

    private static final String OCTET_STREAM_MIME = "application/octet-stream";

    /**
     * MIME 类型到文件类型的不可变映射表
     */
    private static final Map<String, FileType> MIME_TYPE_MAP;

    /**
     * 扩展名到文件类型的不可变映射表
     */
    private static final Map<String, FileType> EXTENSION_MAP;

    // 预构建 MIME 类型与扩展名的只读索引，加速运行时查找
    static {
        Map<String, FileType> mimeMap = new HashMap<>();
        Map<String, FileType> extMap = new HashMap<>();
        for (FileType type : values()) {
            for (String mime : type.acceptedMimeTypes) {
                mimeMap.put(mime, type);
            }
            for (String ext : type.acceptedExtensions) {
                extMap.put(ext, type);
            }
        }
        MIME_TYPE_MAP = Map.copyOf(mimeMap);
        EXTENSION_MAP = Map.copyOf(extMap);
    }

    /**
     * 根据 MIME 类型查找对应的文件类型
     *
     * @param mimeType 原始 MIME 类型字符串
     * @return 匹配的文件类型，未匹配或入参为空时返回空
     */
    public static Optional<FileType> findByMime(String mimeType) {
        if (!StringUtils.hasText(mimeType)) {
            return Optional.empty();
        }
        try {
            // 解析并去除参数部分，仅保留 type/subtype
            MimeType parsed = MimeTypeUtils.parseMimeType(mimeType.strip());
            String normalized = parsed.getType() + "/" + parsed.getSubtype();
            return Optional.ofNullable(MIME_TYPE_MAP.get(normalized));
        } catch (InvalidMimeTypeException ex) {
            return Optional.empty();
        }
    }

    /**
     * 根据 MIME 类型获取对应的文件类型，不支持时抛出业务异常
     *
     * @param mimeType 原始 MIME 类型字符串
     * @return 匹配的文件类型
     */
    public static FileType requireByMimeType(String mimeType) {
        return findByMime(mimeType).orElseThrow(
                () -> new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED));
    }

    /**
     * 根据文件名扩展名查找对应的文件类型
     *
     * @param filename 文件名
     * @return 匹配的文件类型，未匹配或入参为空时返回空
     */
    public static Optional<FileType> findByFilename(String filename) {
        if (!StringUtils.hasText(filename)) {
            return Optional.empty();
        }
        String ext = StringUtils.getFilenameExtension(filename.strip());
        if (!StringUtils.hasText(ext)) {
            return Optional.empty();
        }
        return Optional.ofNullable(EXTENSION_MAP.get(ext.toLowerCase(Locale.ROOT)));
    }

    /**
     * 校验文件名扩展名是否与当前文件类型匹配
     *
     * @param filename 文件名
     * @return 文件名为空、无扩展名或扩展名在允许集合内时返回 true，否则返回 false
     */
    public boolean matchesFilename(String filename) {
        if (!StringUtils.hasText(filename)) {
            return true;
        }
        String ext = StringUtils.getFilenameExtension(filename.strip());
        if (!StringUtils.hasText(ext)) {
            return true;
        }
        return acceptedExtensions.contains(ext.toLowerCase(Locale.ROOT));
    }

    /**
     * 校验内容嗅探识别出的 MIME 类型是否与当前声明类型兼容
     *
     * @param detectedMime Tika 魔数嗅探结果
     * @return 命中兼容集合时返回 true
     */
    public boolean matchesDetectedMime(String detectedMime) {
        if (!StringUtils.hasText(detectedMime)) {
            return false;
        }
        try {
            MimeType parsed = MimeTypeUtils.parseMimeType(detectedMime.strip());
            String normalized = parsed.getType() + "/" + parsed.getSubtype();
            return detectedMimeTypes.contains(normalized);
        } catch (InvalidMimeTypeException ex) {
            return false;
        }
    }

    /**
     * 根据上传请求的 Content-Type 和原始文件名解析文件类型
     *
     * @param contentType  请求头中的 Content-Type
     * @param originalName 原始文件名
     * @return 解析后的文件类型
     */
    public static FileType resolveForUpload(String contentType, String originalName) {
        // Content-Type 为空时回退通过文件名推断文件类型
        if (!StringUtils.hasText(contentType)) {
            return findByFilename(originalName)
                    .orElseThrow(() -> new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED));
        }

        // 解析并规范化 MIME 类型以去除字符集等附加参数
        MimeType parsed;
        try {
            parsed = MimeTypeUtils.parseMimeType(contentType.strip());
        } catch (InvalidMimeTypeException ex) {
            throw new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED);
        }
        String normalized = parsed.getType() + "/" + parsed.getSubtype();

        // 通用二进制流类型时通过文件名推断文件类型
        if (OCTET_STREAM_MIME.equals(normalized)) {
            return findByFilename(originalName)
                    .orElseThrow(() -> new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED));
        }

        // 获取目标文件类型并校验扩展名是否与声明类型一致
        FileType fileType = requireByMimeType(normalized);
        if (!fileType.matchesFilename(originalName)) {
            throw new BusinessException(FileApiCode.FILE_TYPE_NOT_SUPPORTED, "文件扩展名与声明的文件类型不匹配");
        }
        return fileType;
    }

}