package com.nep.yozora.file.job.support;

import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import com.nep.yozora.common.mq.model.MqEvent;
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
     * 根据任务类型匹配对应路由键并附带事件唯一标识用于发送确认追踪
     *
     * @param jobType 文件任务类型
     * @param jobId   文件任务主键标识
     */
    public void publishDispatch(FileJobType jobType, Long jobId) {
        // 按任务类型映射对应的工作队列路由键
        String routingKey = switch (jobType) {
            case VIDEO_HLS -> FileJobMqConstants.VIDEO_HLS_ROUTING_KEY;
        };

        // 封装包含任务标识的调度事件消息
        MqEvent<FileJobDispatchPayload> event = MqEvent.of(
                FileJobMqConstants.DISPATCH_EVENT_TYPE, new FileJobDispatchPayload(jobId));

        // 发送调度消息到工作交换机并绑定关联确认标识
        rabbitTemplate.convertAndSend(
                FileJobMqConstants.WORK_EXCHANGE,
                routingKey,
                event,
                new CorrelationData(event.eventId()));
        log.info("已投递文件处理调度消息: jobId={}, jobType={}, routingKey={}, eventId={}", jobId, jobType, routingKey,
                event.eventId());
    }

    /**
     * 广播文件处理任务终态领域事件至主题交换机
     * 按任务类型与最终状态生成路由键供下游业务按需订阅
     *
     * @param payload 文件任务终态事件负载
     */
    public void publishFinished(FileJobFinishedEvent payload) {
        // 根据任务类型与终态状态构造主题路由键
        String routingKey = FileEventConstants.jobFinishedRoutingKey(payload.jobType(), payload.status());

        // 封装标准领域事件信封
        MqEvent<FileJobFinishedEvent> event = MqEvent.of(
                FileEventConstants.EVENT_TYPE_JOB_FINISHED,
                payload);

        // 发送终态事件至文件领域事件交换机并绑定关联确认标识
        rabbitTemplate.convertAndSend(
                FileEventConstants.EXCHANGE,
                routingKey,
                event,
                new CorrelationData(event.eventId()));
        log.info("已广播文件处理终态事件: jobId={}, jobType={}, status={}, routingKey={}, eventId={}", payload.jobId(),
                payload.jobType(), payload.status(), routingKey, event.eventId());

    }

    public void publishFinishedQuietly(FileJobFinishedEvent payload) {
        try {
            publishFinished(payload);
        } catch (RuntimeException ex) {
            log.error("广播文件处理终态事件失败: jobId={}, jobType={}, status={}", payload.jobId(), payload.jobType(),
                    payload.status(), ex);
        }
    }
}