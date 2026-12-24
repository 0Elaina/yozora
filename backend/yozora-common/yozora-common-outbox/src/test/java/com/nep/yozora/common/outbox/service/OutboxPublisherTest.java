package com.nep.yozora.common.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.nep.yozora.common.core.context.TraceHeaders;
import com.nep.yozora.common.outbox.model.OutboxEvent;
import com.nep.yozora.common.outbox.model.OutboxStatus;
import com.nep.yozora.common.outbox.repository.OutboxEventRepository;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxEventRepository repository;

    @Mock
    private OutboxRelay relay;

    @Mock
    private IdentifierGenerator identifierGenerator;

    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new OutboxPublisher(repository, relay, identifierGenerator, JsonMapper.builder().build());
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void publishPersistsJsonPayloadAndDispatchesAsync() {
        MDC.put(TraceHeaders.MDC_KEY, "req-outbox-1");
        when(identifierGenerator.nextId(any())).thenReturn(10001L);

        long id = publisher.publish("yozora.file.work", "video.hls", "VIDEO_TRANSCODE_REQUESTED",
                new SamplePayload(42L, "hls/2026/12/42/"));

        assertThat(id).isEqualTo(10001L);

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository).insert(captor.capture());
        OutboxEvent inserted = captor.getValue();
        assertThat(inserted.id()).isEqualTo(10001L);
        assertThat(inserted.exchange()).isEqualTo("yozora.file.work");
        assertThat(inserted.routingKey()).isEqualTo("video.hls");
        assertThat(inserted.eventType()).isEqualTo("VIDEO_TRANSCODE_REQUESTED");
        assertThat(inserted.requestId()).isEqualTo("req-outbox-1");
        assertThat(inserted.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(inserted.retryCount()).isZero();
        assertThat(inserted.payloadJson()).contains("\"videoId\":42").contains("hls/2026/12/42/");

        verify(relay).dispatchAsync(10001L);
    }

    private record SamplePayload(Long videoId, String outputPrefix) {
    }
}
