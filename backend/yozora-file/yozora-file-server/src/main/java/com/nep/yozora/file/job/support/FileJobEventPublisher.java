package com.nep.yozora.file.job.support;

import java.util.UUID;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.enums.FileJobType;
import com.nep.yozora.file.api.model.event.FileJobFinishedEvent;
import com.nep.yozora.file.job.constants.FileJobMqConstants;
import com.nep.yozora.file.job.model.dto.FileJobDispatchPayload;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class FileJobEventPublisher {
    private final RabbitTemplate rabbitTemplate;

    /**
     * 投递文件处理任务调度消息至工作交换机
     * 根据任务类型匹配对应路由键，并通过 AMQP 原生消息属性写入消息 ID 与事件类型
     *
     * @param jobType 文件任务类型
     * @param jobId   文件任务主键标识
     */
    public void publishDispatch(FileJobType jobType, Long jobId) {
        String routingKey = switch (jobType) {
            case VIDEO_HLS -> FileJobMqConstants.VIDEO_HLS_ROUTING_KEY;
        };

        String messageId = UUID.randomUUID().toString();
        rabbitTemplate.convertAndSend(
                FileJobMqConstants.WORK_EXCHANGE,
                routingKey,
                new FileJobDispatchPayload(jobId),
                message -> {
                    message.getMessageProperties().setMessageId(messageId);
                    message.getMessageProperties().setType(FileJobMqConstants.DISPATCH_EVENT_TYPE);
                    return message;
                },
                new CorrelationData(messageId));
        log.info("已投递文件处理调度消息: jobId={}, jobType={}, routingKey={}, messageId={}",
                jobId, jobType, routingKey, messageId);
    }

    /**
     * 广播文件处理任务终态领域事件至主题交换机
     * 按任务类型与最终状态生成路由键供下游业务按需订阅
     *
     * @param event 文件任务终态领域事件
     */
    public void publishFinished(FileJobFinishedEvent event) {
        String routingKey = FileEventConstants.jobFinishedRoutingKey(event.jobType(), event.status());

        String messageId = UUID.randomUUID().toString();
        rabbitTemplate.convertAndSend(
                FileEventConstants.EXCHANGE,
                routingKey,
                event,
                message -> {
                    message.getMessageProperties().setMessageId(messageId);
                    message.getMessageProperties().setType(FileEventConstants.EVENT_TYPE_JOB_FINISHED);
                    return message;
                },
                new CorrelationData(messageId));
        log.info("已广播文件处理终态事件: jobId={}, jobType={}, status={}, routingKey={}, messageId={}",
                event.jobId(), event.jobType(), event.status(), routingKey, messageId);
    }

    /**
     * 静默广播文件处理任务终态领域事件，发送失败仅记录告警日志
     *
     * @param event 文件任务终态领域事件
     */
    public void publishFinishedQuietly(FileJobFinishedEvent event) {
        try {
            publishFinished(event);
        } catch (RuntimeException ex) {
            log.error("广播文件处理终态事件失败: jobId={}, jobType={}, status={}",
                    event.jobId(), event.jobType(), event.status(), ex);
        }
    }
}
