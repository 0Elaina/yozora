package com.nep.yozora.file.api.helper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.nep.yozora.common.outbox.service.OutboxPublisher;
import com.nep.yozora.file.api.constants.FileEventConstants;
import com.nep.yozora.file.api.model.event.MediaCleanupRequestedEvent;

@ExtendWith(MockitoExtension.class)
class FileCleanupOutboxHelperTest {

    @Mock
    private OutboxPublisher outboxPublisher;
    @Mock
    private PlatformTransactionManager transactionManager;

    private FileCleanupOutboxHelper helper;

    @BeforeEach
    void setUp() {
        helper = new FileCleanupOutboxHelper(outboxPublisher, transactionManager);
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void publishInTransactionNormalizesDeduplicatesAndPublishes() {
        helper.publishInTransaction(
                List.of(101L, 102L, 101L, 0L, -5L),
                List.of(" hls/2026/12/1/ ", "  ", "hls/2026/12/1/"));

        ArgumentCaptor<MediaCleanupRequestedEvent> captor = ArgumentCaptor.forClass(MediaCleanupRequestedEvent.class);
        verify(outboxPublisher).publish(
                eq(FileEventConstants.WORK_EXCHANGE),
                eq(FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST),
                eq(FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED),
                captor.capture());
        assertThat(captor.getValue().fileIds()).containsExactly(101L, 102L);
        assertThat(captor.getValue().publicPrefixes()).containsExactly("hls/2026/12/1/");
    }

    @Test
    void compensateFilesQuietlyUsesRequiresNewTransactionAndSwallowsSecondaryFailure() {
        TransactionStatus status = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(status);
        doThrow(new IllegalStateException("db down")).when(outboxPublisher).publish(any(), any(), any(), any());

        helper.compensateFilesQuietly(List.of(201L, 201L));

        ArgumentCaptor<TransactionDefinition> defCaptor = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(defCaptor.capture());
        assertThat(defCaptor.getValue().getPropagationBehavior())
                .isEqualTo(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        verify(transactionManager).rollback(status);
    }

    @Test
    void publishInTransactionSkipsWhenInputsEmpty() {
        helper.publishInTransaction(List.of(), List.of("  "));

        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void executeWithRollbackCompensationCompensatesOnlyOnRolledBackStatus() {
        TransactionTemplate businessTx = mock(TransactionTemplate.class);
        TransactionStatus requiresNewStatus = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(requiresNewStatus);
        when(businessTx.execute(any())).thenAnswer(invocation -> {
            TransactionSynchronizationManager.initSynchronization();
            try {
                TransactionCallback<?> callback = invocation.getArgument(0);
                return callback.doInTransaction(null);
            } catch (RuntimeException ex) {
                triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
                throw ex;
            } finally {
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.clearSynchronization();
                }
            }
        });

        assertThatThrownBy(() -> helper.executeWithoutResultWithRollbackCompensation(
                businessTx, List.of(301L), "userId=10", () -> {
                    throw new IllegalStateException("conflict");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("conflict");

        ArgumentCaptor<MediaCleanupRequestedEvent> captor = ArgumentCaptor.forClass(MediaCleanupRequestedEvent.class);
        verify(outboxPublisher).publish(
                eq(FileEventConstants.WORK_EXCHANGE),
                eq(FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST),
                eq(FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED),
                captor.capture());
        assertThat(captor.getValue().fileIds()).containsExactly(301L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void executeWithRollbackCompensationPreservesFilesWhenCommitOutcomeIsUnknown() {
        TransactionTemplate businessTx = mock(TransactionTemplate.class);
        when(businessTx.execute(any())).thenAnswer(invocation -> {
            TransactionSynchronizationManager.initSynchronization();
            try {
                TransactionCallback<?> callback = invocation.getArgument(0);
                callback.doInTransaction(null);
                triggerAfterCompletion(TransactionSynchronization.STATUS_UNKNOWN);
                throw new IllegalStateException("connection lost during commit");
            } finally {
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.clearSynchronization();
                }
            }
        });

        assertThatThrownBy(() -> helper.executeWithoutResultWithRollbackCompensation(
                businessTx, List.of(302L), "userId=10", () -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("connection lost during commit");

        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void executeWithRollbackCompensationDoesNotCompensateWhenCommitted() {
        TransactionTemplate businessTx = mock(TransactionTemplate.class);
        when(businessTx.execute(any())).thenAnswer(invocation -> {
            TransactionSynchronizationManager.initSynchronization();
            try {
                TransactionCallback<?> callback = invocation.getArgument(0);
                Object result = callback.doInTransaction(null);
                triggerAfterCompletion(TransactionSynchronization.STATUS_COMMITTED);
                return result;
            } finally {
                if (TransactionSynchronizationManager.isSynchronizationActive()) {
                    TransactionSynchronizationManager.clearSynchronization();
                }
            }
        });

        String result = helper.executeWithRollbackCompensation(businessTx, List.of(303L), "animeId=1", () -> "ok");

        assertThat(result).isEqualTo("ok");
        verify(outboxPublisher, never()).publish(any(), any(), any(), any());
    }

    @Test
    void executeWithRollbackCompensationCompensatesWhenTransactionFailsBeforeBegin() {
        TransactionTemplate businessTx = mock(TransactionTemplate.class);
        TransactionStatus requiresNewStatus = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(requiresNewStatus);
        when(businessTx.execute(any())).thenThrow(new CannotCreateTransactionException("pool exhausted"));

        assertThatThrownBy(() -> helper.executeWithoutResultWithRollbackCompensation(
                businessTx, List.of(304L), "animeId=2", () -> {
                }))
                .isInstanceOf(CannotCreateTransactionException.class);

        ArgumentCaptor<MediaCleanupRequestedEvent> captor = ArgumentCaptor.forClass(MediaCleanupRequestedEvent.class);
        verify(outboxPublisher).publish(
                eq(FileEventConstants.WORK_EXCHANGE),
                eq(FileEventConstants.ROUTING_KEY_MEDIA_CLEANUP_REQUEST),
                eq(FileEventConstants.EVENT_TYPE_MEDIA_CLEANUP_REQUESTED),
                captor.capture());
        assertThat(captor.getValue().fileIds()).containsExactly(304L);
    }

    private static void triggerAfterCompletion(int status) {
        List<TransactionSynchronization> synchronizations = List.copyOf(
                TransactionSynchronizationManager.getSynchronizations());
        TransactionSynchronizationManager.clearSynchronization();
        for (TransactionSynchronization synchronization : synchronizations) {
            synchronization.afterCompletion(status);
        }
    }
}
