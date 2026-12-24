package com.nep.yozora.file.video.support;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.utils.MathUtils;
import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.file.config.properties.FileTranscodeProperties;
import com.nep.yozora.file.video.model.PlannedRendition;
import com.nep.yozora.file.video.model.VideoProbeMetadata;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class HlsRenditionPlanner {
    private final FileTranscodeProperties transcodeProperties;

    /**
     * 根据视频探测元数据与转码配置规划目标清晰度列表
     * 过滤高于源视频分辨率的档位以避免拉升，无匹配档位时回退至源分辨率并使用最低码率配置
     *
     * @param probe 源视频探测元数据
     * @return 不可变的目标转码档位列表
     */
    public List<PlannedRendition> plan(VideoProbeMetadata probe) {
        List<FileTranscodeProperties.VideoRendition> configured = transcodeProperties.renditions();
        List<PlannedRendition> planned = new ArrayList<>();

        // 遍历配置的转码档位并跳过高于源视频高度的档位
        for (FileTranscodeProperties.VideoRendition rendition : configured) {
            if (rendition.height() > probe.height()) {
                continue;
            }

            // 计算并偶数对齐目标宽度
            int targetHeight = rendition.height();
            int rawWidth = (int) Math.round((double) probe.width() * targetHeight / probe.height());
            int targetWidth = MathUtils.alignEven(rawWidth, 2, true);

            // 仅在源视频包含音频流时配置音频码率
            Integer audioBitrate = probe.hasAudio() ? rendition.audioBitrateKbps() : null;

            planned.add(PlannedRendition.builder()
                    .label(rendition.label())
                    .dirName(StrUtils.toLower(rendition.label()))
                    .width(targetWidth)
                    .height(targetHeight)
                    .videoBitrateKbps(rendition.videoBitrateKbps())
                    .audioBitrateKbps(audioBitrate)
                    .build());
        }

        // 所有配置档位均高于源视频时，按源分辨率降级生成单个保底档位
        if (planned.isEmpty()) {
            FileTranscodeProperties.VideoRendition lowest = configured.getLast();
            int targetHeight = MathUtils.alignEven(probe.height(), 2, false);
            int targetWidth = MathUtils.alignEven(probe.width(), 2, false);

            String label = targetHeight + "P";
            String dirName = targetHeight + "p";

            Integer audioBitrate = probe.hasAudio() ? lowest.audioBitrateKbps() : null;

            return List.of(
                    PlannedRendition.builder()
                            .label(label)
                            .dirName(dirName)
                            .width(targetWidth)
                            .height(targetHeight)
                            .videoBitrateKbps(lowest.videoBitrateKbps())
                            .audioBitrateKbps(audioBitrate)
                            .build());
        }

        return List.copyOf(planned);
    }
}
