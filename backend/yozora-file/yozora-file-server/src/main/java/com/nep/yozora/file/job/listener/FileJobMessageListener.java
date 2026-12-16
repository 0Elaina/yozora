package com.nep.yozora.file.job.listener;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.core.utils.NumberUtils;
import com.nep.yozora.common.mq.model.MqEvent;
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
     * 校验事件负载与任务标识有效性，非法消息记录告警后忽略
     *
     * @param event 包含任务主键标识的调度事件消息
     */
    @RabbitListener(queues = FileJobMqConstants.VIDEO_HLS_QUEUE, containerFactory = FileJobMqConstants.VIDEO_HLS_LISTENER_FACTORY)
    public void onVideoHlsDispatch(MqEvent<FileJobDispatchPayload> event) {
        // 校验事件负载与任务标识有效性，非法消息记录告警并跳过
        if (event == null || event.payload() == null || !NumberUtils.isPositive(event.payload().jobId())) {
            log.warn("忽略非法视频转码调度消息: event={}", event);
            return;
        }
        // 委派任务执行服务处理对应视频转码任务
        fileJobExecutionService.execute(event.payload().jobId());
    }
}
