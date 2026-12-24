package com.nep.yozora.file.work.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import com.nep.yozora.common.core.utils.StrUtils;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.dto.VideoHlsResultDTO;
import com.nep.yozora.file.api.model.enums.FileStatus;
import com.nep.yozora.file.api.model.enums.VideoTranscodeStatus;
import com.nep.yozora.file.api.model.event.VideoTranscodeFinishedEvent;
import com.nep.yozora.file.api.model.event.VideoTranscodeRequestedEvent;
import com.nep.yozora.file.asset.mapper.FileObjectMapper;
import com.nep.yozora.file.asset.model.entity.FileObject;
import com.nep.yozora.file.common.storage.StorageTransferService;
import com.nep.yozora.file.common.utils.ObjectKeyUtils;
import com.nep.yozora.file.config.properties.FileProperties;
import com.nep.yozora.file.video.service.VideoHlsService;
import com.nep.yozora.file.work.constants.FileWorkMqConstants;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 无状态视频 HLS 转码 Worker 服务
 * 执行源文件校验、输出目录幂等清理、FFmpeg 多清晰度转码并通过本地 Outbox 可靠广播终态事件
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoTranscodeWorkerService {

    private final FileObjectMapper fileObjectMapper;
    private final StorageTransferService storageTransferService;
    private final VideoHlsService videoHlsService;
    private final OutboxPublisher outboxPublisher;
    private final TransactionTemplate transactionTemplate;
    private final FileProperties fileProperties;

    /**
     * 处理单条视频 HLS 转码请求并通过 Outbox 持久化终态事件
     *
     * @param request 视频转码请求事件
     */
    public void process(VideoTranscodeRequestedEvent request) {
        String targetBucket = fileProperties.storage().publicBucket();
        String outputPrefix = null;

        try {
            outputPrefix = ObjectKeyUtils.normalizeHlsOutputPrefix(request.outputPrefix());

            FileObject sourceFile = fileObjectMapper.selectById(request.sourceFileId());
            if (sourceFile == null || sourceFile.getStatus() != FileStatus.AVAILABLE) {
                throw new IllegalStateException("源文件不存在或已不可用: sourceFileId=" + request.sourceFileId());
            }

            // 执行前先清理目标输出目录残留对象，确保重试幂等
            storageTransferService.deleteByPrefix(targetBucket, outputPrefix);

            VideoHlsResultDTO result = videoHlsService.transcodeToHls(
                    request.videoId(),
                    sourceFile.getBucket(),
                    sourceFile.getObjectKey(),
                    targetBucket,
                    outputPrefix);

            publishFinishedViaOutbox(VideoTranscodeFinishedEvent.builder()
                    .videoId(request.videoId())
                    .attempt(request.attempt())
                    .sourceFileId(request.sourceFileId())
                    .status(VideoTranscodeStatus.SUCCEEDED)
                    .result(result)
                    .errorMessage(null)
                    .finishedAt(TimeUtils.utcNow())
                    .build());
            log.info("视频 HLS 转码完成并已写入 Outbox: videoId={}, attempt={}, sourceFileId={}, outputPrefix={}",
                    request.videoId(), request.attempt(), request.sourceFileId(), outputPrefix);
        } catch (RuntimeException ex) {
            log.error("视频 HLS 转码执行失败: videoId={}, attempt={}, sourceFileId={}, outputPrefix={}",
                    request.videoId(), request.attempt(), request.sourceFileId(), outputPrefix, ex);

            if (outputPrefix != null) {
                storageTransferService.deleteByPrefixQuietly(targetBucket, outputPrefix);
            }
            String rawError = StringUtils.hasText(ex.getMessage())
                    ? ex.getMessage().strip()
                    : ex.getClass().getSimpleName();
            String errorMessage = StrUtils.limit(rawError, FileWorkMqConstants.MAX_ERROR_MESSAGE_LENGTH);

            publishFinishedViaOutbox(VideoTranscodeFinishedEvent.builder()
                    .videoId(request.videoId())
                    .attempt(request.attempt())
                    .sourceFileId(request.sourceFileId())
                    .status(VideoTranscodeStatus.FAILED)
                    .result(null)
                    .errorMessage(errorMessage)
                    .finishedAt(TimeUtils.utcNow())
                    .build());
        }
    }

    private void publishFinishedViaOutbox(VideoTranscodeFinishedEvent event) {
        String routingKey = FileEventConstants.videoTranscodeFinishedRoutingKey(event.status());
        transactionTemplate.executeWithoutResult(status -> outboxPublisher.publish(
                FileEventConstants.EXCHANGE,
                routingKey,
                FileEventConstants.EVENT_TYPE_VIDEO_TRANSCODE_FINISHED,
                event));
    }
}
