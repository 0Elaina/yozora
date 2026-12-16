package com.nep.yozora.file.video.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.dto.VideoHlsVariantDTO;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.common.storage.model.StorageUploadItem;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.video.constants.HlsConstants;
import com.nep.yozora.file.video.model.PlannedRendition;
import com.nep.yozora.file.video.model.VideoProbeMetadata;

import lombok.RequiredArgsConstructor;

/**
 * HLS 转码产物上传器
 * 按切片、子播放清单、主播放清单的顺序将本地转码输出上传至对象存储并组装结果元数据
 */
@Component
@RequiredArgsConstructor
public class HlsOutputUploader {
    private final StorageTransferService storageTransferService;

    /**
     * 扫描本地 HLS 转码输出目录并按安全顺序上传至目标存储桶
     * 先批量上传所有媒体切片，再上传各清晰度子清单，最后上传主播放清单以保证对外可见时引用完整
     *
     * @param outputDir    本地转码输出根目录
     * @param targetBucket 目标对象存储桶名称
     * @param outputPrefix 目标存储对象目录前缀
     * @param probe        源视频探测元数据
     * @param renditions   计划生成的清晰度档位列表
     * @return 包含主清单键、各清晰度变体信息及源视频元数据的转码结果
     */
    public VideoHlsResultDTO upload(
            Path outputDir,
            String targetBucket,
            String outputPrefix,
            VideoProbeMetadata probe,
            List<PlannedRendition> renditions) {
        // 规范化存储目录前缀，确保末尾路径分隔符一致
        String normalizedPrefix = ObjectKeyUtils.normalizeDirectoryPrefix(outputPrefix);
        List<VideoHlsVariantDTO> variants = new ArrayList<>(renditions.size());

        // 分别收集切片与子播放清单上传项，便于分阶段控制上传顺序
        List<StorageUploadItem> segmentItems = new ArrayList<>();
        List<StorageUploadItem> variantPlaylistItems = new ArrayList<>();

        for (PlannedRendition rendition : renditions) {
            // 定位当前清晰度子目录并按文件名升序筛选所有 TS 切片文件
            Path renditionDir = outputDir.resolve(rendition.dirName());
            List<Path> segments;
            try (Stream<Path> files = Files.list(renditionDir)) {
                segments = files
                        .filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(HlsConstants.SEGMENT_FILE_SUFFIX))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
            } catch (IOException ex) {
                throw new IllegalStateException("遍历本地清晰度输出目录失败: " + renditionDir, ex);
            }

            // 校验当前清晰度至少生成一个有效切片文件
            if (segments.isEmpty()) {
                throw new IllegalStateException("转码清晰度目录未生成任何切片文件: " + rendition.dirName());
            }

            for (Path segment : segments) {
                // 组装单个切片的对象键与上传元数据
                String objectKey = normalizedPrefix + rendition.dirName() + "/" + segment.getFileName().toString();
                segmentItems.add(StorageUploadItem.builder()
                        .sourceFile(segment)
                        .objectKey(objectKey)
                        .contentType(HlsConstants.SEGMENT_CONTENT_TYPE)
                        .cacheControl(HlsConstants.SEGMENT_CACHE_CONTROL)
                        .build());

            }

            // 组装当前清晰度子播放清单的上传项
            String variantPlaylistKey = normalizedPrefix + rendition.playlistRelativePath();
            Path variantPlaylistFile = outputDir.resolve(rendition.playlistRelativePath());

            variantPlaylistItems.add(StorageUploadItem.builder()
                    .sourceFile(variantPlaylistFile)
                    .objectKey(variantPlaylistKey)
                    .contentType(HlsConstants.PLAYLIST_CONTENT_TYPE)
                    .cacheControl(HlsConstants.PLAYLIST_CACHE_CONTROL)
                    .build());

            // 记录当前清晰度变体的返回元数据
            variants.add(VideoHlsVariantDTO.builder()
                    .label(rendition.label())
                    .width(rendition.width())
                    .height(rendition.height())
                    .videoBitrateKbps(rendition.videoBitrateKbps())
                    .audioBitrateKbps(rendition.audioBitrateKbps())
                    .playlistKey(variantPlaylistKey)
                    .build());
        }

        // 先并发上传全部媒体切片，再并发上传各清晰度子播放清单
        storageTransferService.uploadFiles(targetBucket, segmentItems);
        storageTransferService.uploadFiles(targetBucket, variantPlaylistItems);

        // 最后上传主播放清单，确保所有下级清单和切片均已就绪
        String masterPlaylistKey = normalizedPrefix + HlsConstants.MASTER_PLAYLIST_NAME;
        Path masterPlaylistFile = outputDir.resolve(HlsConstants.MASTER_PLAYLIST_NAME);

        storageTransferService.uploadFile(
                targetBucket,
                masterPlaylistKey,
                masterPlaylistFile,
                HlsConstants.PLAYLIST_CONTENT_TYPE,
                HlsConstants.PLAYLIST_CACHE_CONTROL);

        // 汇总并返回完整的 HLS 转码结果
        return VideoHlsResultDTO.builder()
                .durationSeconds(probe.durationSeconds())
                .sourceWidth(probe.width())
                .sourceHeight(probe.height())
                .masterPlaylistKey(masterPlaylistKey)
                .variants(variants)
                .build();
    }
}