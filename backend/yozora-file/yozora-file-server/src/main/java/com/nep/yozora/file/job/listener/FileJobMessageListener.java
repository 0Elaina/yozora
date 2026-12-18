package com.nep.yozora.file.job.listener;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.file.job.constants.FileJobMqConstants;
import com.nep.yozora.file.job.model.dto.FileJobDispatchPayload;
import com.nep.yozora.file.job.service.FileJobExecutionService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class FileJobMessageListener {
    private final FileJobExecutionService fileJobExecutionService;

    /**
     * 消费视频 HLS 转码任务调度消息并触发任务执行
     * 校验消息负载与任务标识有效性，非法消息记录告警后忽略
     *
     * @param payload 包含任务主键标识的调度消息负载
     */
    @RabbitListener(queues = FileJobMqConstants.VIDEO_HLS_QUEUE, containerFactory = FileJobMqConstants.VIDEO_HLS_LISTENER_FACTORY)
    public void onVideoHlsDispatch(FileJobDispatchPayload payload) {
        if (payload == null || !NumberUtils.isPositive(payload.jobId())) {
            log.warn("忽略非法视频转码调度消息: payload={}", payload);
            return;
        }
        fileJobExecutionService.execute(payload.jobId());
    }
}
