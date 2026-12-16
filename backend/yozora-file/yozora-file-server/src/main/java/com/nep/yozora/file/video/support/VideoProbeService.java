package com.nep.yozora.file.video.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.nep.yozora.file.common.process.CommandProcessUtils;
import com.nep.yozora.file.common.process.CommandResult;
import com.nep.yozora.file.config.properties.FileJobProperties;
import com.nep.yozora.file.video.constants.HlsConstants;
import com.nep.yozora.file.video.model.VideoProbeMetadata;

@Slf4j
@Component
@RequiredArgsConstructor
public class VideoProbeService {
    private final FileJobProperties fileJobProperties;
    private final JsonMapper jsonMapper;

    /**
     * 调用 ffprobe 探测视频文件并解析媒体元数据
     * 以 JSON 格式输出封装与流信息并在执行失败时抛出异常
     *
     * @param sourceFile 待探测的源视频文件路径
     * @return 解析得到的视频探测元数据
     */
    public VideoProbeMetadata probe(Path sourceFile) {
        // 组装 ffprobe 探测命令参数
        List<String> command = List.of(
                fileJobProperties.transcode().ffprobePath(),
                "-v",
                "error",
                "-print_format",
                "json",
                "-show_format",
                "-show_streams",
                sourceFile.toAbsolutePath().toString());

        // 执行外部探测命令并获取结果
        CommandResult result = CommandProcessUtils.execute(
                command,
                null,
                fileJobProperties.transcode().probeTimeout(),
                HlsConstants.MAX_ERROR_MESSAGE_LENGTH);

        // 校验命令退出状态，失败时记录告警并抛出异常
        if (!result.isSuccess()) {
            log.warn("ffprobe 探测视频失败: sourceFile={}, exitCode={}, stderr={}", sourceFile, result.exitCode(),
                    result.stderr());
            throw new IllegalStateException("ffprobe 探测视频失败(exit=" + result.exitCode() + "): " + result.stderr());
        }

        // 解析标准输出中的 JSON 元数据
        return parseProbeOutput(result.stdout());
    }

    /**
     * 解析视频探测输出的 JSON 内容并提取基础元数据
     * 自动过滤封面图片流，提取首个有效视频流、音频流索引、分辨率与时长
     *
     * @param stdout 探测命令的标准输出 JSON 文本
     * @return 解析得到的视频探测元数据
     */
    private VideoProbeMetadata parseProbeOutput(String stdout) {
        JsonNode root = jsonMapper.readTree(stdout);

        JsonNode videoStream = null;
        Integer audioStreamIndex = null;

        // 遍历所有媒体流并定位首个有效视频流与音频流
        for (JsonNode stream : root.path("streams")) {
            String codecType = stream.path("codec_type").asString("");

            if (videoStream == null && "video".equals(codecType)) {
                // 排除作为封面嵌入的静态图片流
                int attachedPic = stream.path("disposition").path("attached_pic").asInt(0);
                if (attachedPic != 1) {
                    videoStream = stream;
                }
            } else if (audioStreamIndex == null && "audio".equals(codecType)) {
                int index = stream.path("index").asInt(-1);
                if (index >= 0) {
                    audioStreamIndex = index;
                }
            }
        }
        if (videoStream == null) {
            throw new IllegalStateException("视频文件中未检测到有效视频流");
        }

        // 提取并校验视频流索引与分辨率
        int videoStreamIndex = videoStream.path("index").asInt(-1);
        int width = videoStream.path("width").asInt(0);
        int height = videoStream.path("height").asInt(0);

        if (videoStreamIndex < 0 || width <= 0 || height <= 0) {
            throw new IllegalStateException("无法解析视频分辨率或流索引");
        }

        // 解析视频时长并组装元数据对象
        int durationSeconds = parseDurationSeconds(root, videoStream);
        return VideoProbeMetadata.builder()
                .videoStreamIndex(videoStreamIndex)
                .audioStreamIndex(audioStreamIndex)
                .width(width)
                .height(height)
                .durationSeconds(durationSeconds)
                .build();
    }

    /**
     * 从探测结果中解析视频时长并取整为秒
     * 优先读取封装格式时长，缺失或无效时回退至视频流时长
     *
     * @param root        探测结果的根节点
     * @param videoStream 视频流节点
     * @return 至少为 1 的视频时长（秒）
     */
    private int parseDurationSeconds(JsonNode root, JsonNode videoStream) {
        // 依次从封装格式和视频流中提取候选时长
        String[] candidates = {
                root.path("format").path("duration").asString(""),
                videoStream.path("duration").asString("")
        };

        for (String candidate : candidates) {
            if (!StringUtils.hasText(candidate)) {
                continue;
            }

            try {
                // 解析为有效正数后四舍五入，且至少返回 1 秒
                double seconds = Double.parseDouble(candidate.strip());
                if (Double.isFinite(seconds) && seconds > 0) {
                    return (int) Math.max(1L, Math.round(seconds));
                }
            } catch (NumberFormatException ignored) {
                // 格式非法时忽略并尝试下一个候选值
            }
        }

        throw new IllegalStateException("无法解析视频有效时长");
    }
}