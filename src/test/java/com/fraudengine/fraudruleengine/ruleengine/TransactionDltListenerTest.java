package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.kafka.TransactionDltListener;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

public class TransactionDltListenerTest {

    @Test
    void shouldMarkReplayAsFailed() {

        DltReplayClaimService claimService = mock(DltReplayClaimService.class);

        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener = new TransactionDltListener(claimService, objectMapper);

        String transactionJson = """
            {
                "transactionId": "TXN-001"
            }
            """;

        String attemptId = "attempt-001";

        listener.listen(transactionJson, attemptId);

        verify(claimService).markFailed("TXN-001", "attempt-001");

    }

    @Test
    void shouldIgnoreOriginalDltMessageWithoutReplayAttemptId() {

        DltReplayClaimService claimService = mock(DltReplayClaimService.class);

        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener = new TransactionDltListener(claimService, objectMapper);

        String transactionJson = """
            {
                "transactionId": "TXN-002"
            }
            """;

        listener.listen(transactionJson, null);

        verifyNoInteractions(claimService);
    }

    @Test
    void shouldRejectMalformedDltJson() {

        DltReplayClaimService claimService =
                mock(DltReplayClaimService.class);

        ObjectMapper objectMapper = new ObjectMapper();

        TransactionDltListener listener =
                new TransactionDltListener(claimService, objectMapper);

        String invalidJson = "{ invalid json }";

        assertThrows(
                IllegalArgumentException.class,
                () -> listener.listen(invalidJson, "attempt-001")
        );

        verifyNoInteractions(claimService);
    }

}
