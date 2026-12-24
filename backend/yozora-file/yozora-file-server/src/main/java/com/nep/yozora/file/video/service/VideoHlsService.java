package com.nep.yozora.file.video.service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.config.properties.FileTranscodeProperties;
import com.nep.yozora.file.video.model.PlannedRendition;
import com.nep.yozora.file.video.model.VideoProbeMetadata;
import com.nep.yozora.file.video.support.FfmpegHlsTranscoder;
import com.nep.yozora.file.video.support.HlsOutputUploader;
import com.nep.yozora.file.video.support.HlsRenditionPlanner;
import com.nep.yozora.file.video.support.VideoProbeService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 视频 HLS 转码处理服务（对外唯一门面，串联探测、规划、转码与三阶段上传）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoHlsService {

    private final FileTranscodeProperties transcodeProperties;
    private final StorageTransferService storageTransferService;
    private final VideoProbeService videoProbeService;
    private final HlsRenditionPlanner hlsRenditionPlanner;
    private final FfmpegHlsTranscoder ffmpegHlsTranscoder;
    private final HlsOutputUploader hlsOutputUploader;

    /**
     * 执行视频 HLS 转码全流程并返回转码产物元数据
     * 依次完成源文件下载、媒体探测、清晰度规划、FFmpeg 转码与产物上传，并在结束时清理本地临时目录
     *
     * @param workDirName     单次执行隔离目录名，用于隔离重复或并发执行的本地工作目录
     * @param sourceBucket    源视频所在存储桶名称
     * @param sourceObjectKey 源视频对象键
     * @param targetBucket    转码产物目标存储桶名称
     * @param outputPrefix    转码产物目标目录前缀
     * @return 包含主清单键与各清晰度变体信息的转码结果
     */
    public VideoHlsResultDTO transcodeToHls(
            String workDirName,
            String sourceBucket,
            String sourceObjectKey,
            String targetBucket,
            String outputPrefix) {
        // 按单次执行标识构建独立的本地工作目录与输出目录
        Path jobWorkDir = Path.of(transcodeProperties.workDir(), workDirName);
        Path outputDir = jobWorkDir.resolve("output");

        try {
            // 提取源文件扩展名并拼接本地临时源文件路径
            String ext = StrUtils.toLower(StringUtils.getFilenameExtension(sourceObjectKey));
            if (ext == null) {
                ext = "video";
            }
            Path localSource = jobWorkDir.resolve("source." + ext);

            // 从对象存储下载源视频至本地工作目录
            storageTransferService.downloadToFile(
                    sourceBucket,
                    sourceObjectKey,
                    localSource);

            // 探测源视频元数据并规划目标清晰度档位
            VideoProbeMetadata probe = videoProbeService.probe(localSource);
            List<PlannedRendition> renditions = hlsRenditionPlanner.plan(probe);

            // 执行 FFmpeg 多清晰度 HLS 转码
            ffmpegHlsTranscoder.transcode(localSource, outputDir, probe, renditions);

            // 上传转码产物至目标存储桶并返回结果元数据
            return hlsOutputUploader.upload(outputDir, targetBucket, outputPrefix, probe, renditions);
        } finally {
            // 无论成功或失败均递归清理本次执行的本地临时目录
            try {
                FileSystemUtils.deleteRecursively(jobWorkDir);
            } catch (IOException ex) {
                log.warn("清理本地转码工作目录失败: workDirName={}, workDir={}", workDirName, jobWorkDir, ex);
            }
        }
    }
}
