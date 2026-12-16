package com.nep.yozora.file.video.support;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

import org.springframework.stereotype.Component;

import com.nep.yozora.file.common.process.CommandProcessUtils;
import com.nep.yozora.file.common.process.CommandResult;
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.video.constants.HlsConstants;
import com.nep.yozora.file.video.model.PlannedRendition;
import com.nep.yozora.file.video.model.VideoProbeMetadata;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class FfmpegHlsTranscoder {
    private final FileJobProperties fileJobProperties;

    /**
     * 调用 FFmpeg 将源视频转码为多清晰度 HLS 流
     * 依次完成输出目录初始化、外部转码命令执行及产物清单校验
     *
     * @param sourceFile 待转码的源视频文件路径
     * @param outputDir  转码输出根目录
     * @param probe      源视频探测元数据
     * @param renditions 计划生成的清晰度档位列表
     */
    public void transcode(
            Path sourceFile,
            Path outputDir,
            VideoProbeMetadata probe,
            List<PlannedRendition> renditions) {
        // 校验转码清晰度档位非空
        if (renditions == null || renditions.isEmpty()) {
            throw new IllegalArgumentException("转码清晰度档位不能为空");
        }

        // 预先创建输出根目录及各清晰度子目录
        try {
            Files.createDirectories(outputDir);
            for (PlannedRendition rendition : renditions) {
                Files.createDirectories(outputDir.resolve(rendition.dirName()));
            }
        } catch (IOException ex) {
            throw new IllegalStateException("创建转码输出目录失败: " + outputDir, ex);
        }

        // 构建并执行 FFmpeg 转码命令
        List<String> command = buildCommand(sourceFile, probe, renditions);
        CommandResult result = CommandProcessUtils.executeWithTailLogs(
                command,
                outputDir,
                fileJobProperties.transcode().processTimeout(),
                HlsConstants.MAX_PROCESS_LOG_LINES,
                HlsConstants.MAX_ERROR_MESSAGE_LENGTH);

        // 校验命令执行结果，失败时记录告警并抛出异常
        if (!result.isSuccess()) {
            log.warn("FFmpeg 转码失败: sourceFile={}, exitCode={}, detail={}",
                    sourceFile, result.exitCode(), result.stderr());
            throw new IllegalStateException("FFmpeg 转码失败(exit=" + result.exitCode() + "): " + result.stderr());
        }

        // 校验主播放清单及各清晰度子清单是否完整生成
        verifyOutputs(outputDir, renditions);
    }

    /**
     * 构建多清晰度 HLS 转码的 FFmpeg 命令参数列表
     * 组合基础输入、视频缩放滤镜、各清晰度音视频编码参数及 HLS 切片输出配置
     *
     * @param sourceFile 待转码的源视频文件路径
     * @param probe      源视频探测元数据
     * @param renditions 计划生成的清晰度档位列表
     * @return 完整的 FFmpeg 命令参数列表
     */
    private List<String> buildCommand(Path sourceFile, VideoProbeMetadata probe, List<PlannedRendition> renditions) {
        FileJobProperties.Transcode transcode = fileJobProperties.transcode();
        List<String> command = new ArrayList<>();

        // 配置基础执行选项与输入源文件路径
        command.add(transcode.ffmpegPath());
        command.add("-y");
        command.add("-hide_banner");
        command.add("-loglevel");
        command.add("warning");
        command.add("-i");
        command.add(sourceFile.toAbsolutePath().toString());

        // 挂载多清晰度视频缩放复合滤镜
        command.add("-filter_complex");
        command.add(buildFilterComplex(probe.videoStreamIndex(), renditions));

        StringJoiner varStreamMap = new StringJoiner(" ");
        for (int i = 0; i < renditions.size(); i++) {
            PlannedRendition rendition = renditions.get(i);

            // 映射当前清晰度的缩放视频流与源音频流
            command.add("-map");
            command.add("[v" + i + "]");
            if (probe.hasAudio()) {
                command.add("-map");
                command.add("0:" + probe.audioStreamIndex());
            }

            // 当前清晰度视频流专属编码与码率上限参数
            command.add("-c:v:" + i);
            command.add("libx264");
            command.add("-maxrate:v:" + i);
            command.add(rendition.videoBitrateKbps() + "k");
            command.add("-bufsize:v:" + i);
            command.add((rendition.videoBitrateKbps() * 2) + "k");

            // 存在音频流时配置音频流专属码率并追加到变体流映射，否则仅映射视频流
            if (probe.hasAudio()) {
                command.add("-c:a:" + i);
                command.add("aac");
                command.add("-b:a:" + i);
                command.add(rendition.audioBitrateKbps() + "k");
                varStreamMap.add("v:" + i + ",a:" + i + ",name:" + rendition.dirName());
            } else {
                varStreamMap.add("v:" + i + ",name:" + rendition.dirName());
            }
        }

        // 所有档位共享的视频编码参数（固定 GOP 保证多清晰度切换关键帧对齐）
        command.add("-preset");
        command.add(transcode.preset());
        command.add("-crf");
        command.add(String.valueOf(transcode.crf()));
        command.add("-pix_fmt");
        command.add("yuv420p");
        command.add("-g");
        command.add(String.valueOf(HlsConstants.KEYFRAME_INTERVAL));
        command.add("-sc_threshold");
        command.add("0");

        if (probe.hasAudio()) {
            command.add("-ac");
            command.add("2");
            command.add("-ar");
            command.add("48000");
        }

        // HLS 点播复用与主清单生成参数（基于工作目录输出干净相对路径）
        command.add("-f");
        command.add("hls");
        command.add("-hls_time");
        command.add(String.valueOf(transcode.segmentDurationSeconds()));
        command.add("-hls_playlist_type");
        command.add("vod");
        command.add("-hls_flags");
        command.add("independent_segments");
        command.add("-hls_segment_filename");
        command.add("%v/seg_%05d.ts");
        command.add("-master_pl_name");
        command.add(HlsConstants.MASTER_PLAYLIST_NAME);
        command.add("-var_stream_map");
        command.add(varStreamMap.toString());
        command.add("%v/index.m3u8");

        return command;
    }

    /**
     * 构建 FFmpeg 视频缩放复合滤镜表达式
     * 单清晰度直接执行缩放，多清晰度先通过 split 分流再分别缩放到对应分辨率
     *
     * @param videoStreamIndex 源视频流索引
     * @param renditions       计划生成的清晰度档位列表
     * @return 拼接完成的 filter_complex 滤镜字符串
     */
    private String buildFilterComplex(int videoStreamIndex, List<PlannedRendition> renditions) {
        // 单一清晰度无需分流，直接缩放输出
        if (renditions.size() == 1) {
            PlannedRendition single = renditions.getFirst();
            return "[0:" + videoStreamIndex + "]scale=" + single.width() + ":" + single.height() + "[v0]";
        }

        // 多清晰度场景先将源视频流拆分为多路
        StringBuilder splitPart = new StringBuilder(
                "[0:" + videoStreamIndex + "]split=" + renditions.size());
        StringJoiner graph = new StringJoiner(";");

        for (int i = 0; i < renditions.size(); i++) {
            splitPart.append("[vs").append(i).append(']');
        }
        graph.add(splitPart.toString());

        // 为每路分支分别拼接对应的目标分辨率缩放滤镜
        for (int i = 0; i < renditions.size(); i++) {
            PlannedRendition r = renditions.get(i);
            graph.add("[vs" + i + "]scale=" + r.width() + ":" + r.height() + "[v" + i + "]");
        }

        return graph.toString();
    }

    /**
     * 校验转码输出目录中是否完整生成主播放清单及各清晰度播放清单
     * 缺失任一预期清单文件时抛出异常
     *
     * @param outputDir  转码输出根目录
     * @param renditions 计划生成的清晰度档位列表
     */
    private void verifyOutputs(Path outputDir, List<PlannedRendition> renditions) {
        // 校验主播放清单文件是否存在
        if (!Files.isRegularFile(outputDir.resolve(HlsConstants.MASTER_PLAYLIST_NAME))) {
            throw new IllegalStateException("FFmpeg 未生成主播放清单: " + HlsConstants.MASTER_PLAYLIST_NAME);
        }

        // 遍历校验各清晰度对应的子播放清单文件
        for (PlannedRendition rendition : renditions) {
            String relativePath = rendition.playlistRelativePath();
            if (!Files.isRegularFile(outputDir.resolve(relativePath))) {
                throw new IllegalStateException("FFmpeg 未生成清晰度播放清单: " + relativePath);
            }
        }
    }
}
