package com.nep.yozora.common.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.core.utils.TimeUtils;
import com.nep.yozora.common.outbox.model.OutboxEvent;
import com.nep.yozora.common.outbox.model.OutboxStatus;
import com.nep.yozora.common.outbox.properties.OutboxProperties;
import com.nep.yozora.common.outbox.repository.OutboxEventRepository;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock
    private OutboxEventRepository repository;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Mock
    private TransactionTemplate transactionTemplate;

    private OutboxProperties properties;
    private OutboxRelay relay;
    private JsonMapper jsonMapper;

    @BeforeEach
    void setUp() {
        jsonMapper = JsonMapper.builder().build();
        properties = new OutboxProperties(
                true,
                Duration.ofSeconds(5),
                Duration.ofHours(1),
                Duration.ofSeconds(60),
                Duration.ofSeconds(2),
                Duration.ofSeconds(5),
                Duration.ofMinutes(10),
                Duration.ofDays(7),
                50,
                3,
                500);
        Executor directExecutor = Runnable::run;
        relay = new OutboxRelay(repository, rabbitTemplate, transactionTemplate, directExecutor, properties);

        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(org.mockito.Mockito.mock(TransactionStatus.class));
        });
    }

    @Test
    void dispatchByIdMarksSentWhenBrokerAcksAndMessageIsDeserializable() {
        OutboxEvent event = buildEvent(1001L, 0);
        when(repository.claimById(eq(1001L), any(), any())).thenReturn(Optional.of(event));

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        doAnswer(invocation -> {
            CorrelationData cd = invocation.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).send(eq(event.exchange()), eq(event.routingKey()), messageCaptor.capture(), any());

        boolean sent = relay.dispatchById(1001L);

        assertThat(sent).isTrue();
        verify(repository).markSent(eq(1001L), any());
        verify(repository, never()).markRetry(any(), anyInt(), any(), any());
        verify(repository, never()).markDead(any(), anyInt(), any());

        // 校验发出的原生 JSON 消息头与 JacksonJsonMessageConverter 推断反序列化兼容
        Message sentMessage = messageCaptor.getValue();
        assertThat(sentMessage.getMessageProperties().getMessageId()).isEqualTo("1001");
        assertThat(sentMessage.getMessageProperties().getType()).isEqualTo("VIDEO_TRANSCODE_REQUESTED");
        assertThat((Object) sentMessage.getMessageProperties().getHeader(TraceHeaders.REQUEST_ID))
                .isEqualTo("req-trace-1");

        sentMessage.getMessageProperties().setInferredArgumentType(SampleEvent.class);
        JacksonJsonMessageConverter converter = new JacksonJsonMessageConverter(jsonMapper);
        Object converted = converter.fromMessage(sentMessage);
        assertThat(converted).isEqualTo(new SampleEvent(99L, "hls/2026/12/99/"));
    }

    @Test
    void relayPendingBatchSchedulesRetryWhenBrokerReturnsUnroutableMessage() {
        OutboxEvent event = buildEvent(1002L, 0);
        when(repository.claimDueBatch(any(), any(), eq(50))).thenReturn(List.of(event));

        doAnswer(invocation -> {
            CorrelationData cd = invocation.getArgument(3);
            Message message = invocation.getArgument(2);
            cd.setReturned(new ReturnedMessage(message, 312, "NO_ROUTE", event.exchange(), event.routingKey()));
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).send(eq(event.exchange()), eq(event.routingKey()), any(), any());

        int sentCount = relay.relayPendingBatch();

        assertThat(sentCount).isZero();
        verify(repository, never()).markSent(any(), any());
        verify(repository).markRetry(eq(1002L), eq(1), any(), any());
    }

    @Test
    void relayPendingBatchMarksDeadWhenMaxRetriesReached() {
        OutboxEvent event = buildEvent(1003L, 2);
        when(repository.claimDueBatch(any(), any(), eq(50))).thenReturn(List.of(event));

        doAnswer(invocation -> {
            CorrelationData cd = invocation.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(false, "broker nack"));
            return null;
        }).when(rabbitTemplate).send(eq(event.exchange()), eq(event.routingKey()), any(), any());

        int sentCount = relay.relayPendingBatch();

        assertThat(sentCount).isZero();
        verify(repository).markDead(eq(1003L), eq(3), any());
        verify(repository, never()).markRetry(any(), anyInt(), any(), any());
    }

    private OutboxEvent buildEvent(Long id, int retryCount) {
        OffsetDateTime now = TimeUtils.utcNow();
        return new OutboxEvent(
                id,
                "yozora.file.work",
                "video.hls",
                "VIDEO_TRANSCODE_REQUESTED",
                "{\"videoId\":99,\"outputPrefix\":\"hls/2026/12/99/\"}",
                "req-trace-1",
                OutboxStatus.PENDING,
                retryCount,
                now,
                null,
                null,
                now);
    }

    public record SampleEvent(Long videoId, String outputPrefix) {
    }
}
