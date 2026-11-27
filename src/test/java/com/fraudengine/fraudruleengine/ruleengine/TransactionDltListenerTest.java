package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.kafka.TransactionDltListener;
import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

public class TransactionDltListenerTest {

    @Test
    void shouldMarkReplayAsFailed() {
        // Arrange
        DltReplayClaimService claimService = mock(DltReplayClaimService.class);
        FraudMetrics fraudMetrics = mock(FraudMetrics.class);
        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener =
                new TransactionDltListener(claimService, objectMapper, fraudMetrics);

        String transactionJson = """
                {
                    "transactionId": "TXN-001"
                }
                """;

        String attemptId = "attempt-001";

        // Act
        listener.listen(transactionJson, attemptId);

        // Assert
        verify(claimService).markFailed("TXN-001", "attempt-001");
        verify(fraudMetrics).recordDltRecordReceived();
    }

    @Test
    void shouldIgnoreOriginalDltMessageWithoutReplayAttemptId() {
        // Arrange
        DltReplayClaimService claimService = mock(DltReplayClaimService.class);
        FraudMetrics fraudMetrics = mock(FraudMetrics.class);
        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener =
                new TransactionDltListener(claimService, objectMapper, fraudMetrics);

        String transactionJson = """
                {
                    "transactionId": "TXN-002"
                }
                """;

        // Act
        listener.listen(transactionJson, null);

        // Assert
        verifyNoInteractions(claimService);
        verify(fraudMetrics).recordDltRecordReceived();
    }

    @Test
    void shouldRejectMalformedDltJson() {
        // Arrange
        DltReplayClaimService claimService = mock(DltReplayClaimService.class);
        FraudMetrics fraudMetrics = mock(FraudMetrics.class);
        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener =
                new TransactionDltListener(claimService, objectMapper, fraudMetrics);

        String invalidJson = "{ invalid json }";

        // Act
        assertThrows(
                IllegalArgumentException.class,
                () -> listener.listen(invalidJson, "attempt-001")
        );

        // Assert
        verifyNoInteractions(claimService);
        verify(fraudMetrics).recordDltRecordReceived();
    }

    @Test
    void shouldContinueProcessingDltRecordWhenMetricRecordingFails() {
        // Arrange
        DltReplayClaimService claimService = mock(DltReplayClaimService.class);
        FraudMetrics fraudMetrics = mock(FraudMetrics.class);
        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener =
                new TransactionDltListener(claimService, objectMapper, fraudMetrics);

        String transactionJson = """
                {
                    "transactionId": "TXN-003"
                }
                """;

        doThrow(new IllegalStateException("Simulated metric recording failure"))
                .when(fraudMetrics).recordDltRecordReceived();

        // Act
        listener.listen(transactionJson, "attempt-003");

        // Assert
        verify(fraudMetrics).recordDltRecordReceived();
        verify(claimService).markFailed("TXN-003", "attempt-003");
    }
}