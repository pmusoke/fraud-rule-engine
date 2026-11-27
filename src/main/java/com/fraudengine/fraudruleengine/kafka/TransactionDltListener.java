package com.fraudengine.fraudruleengine.kafka;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import jakarta.annotation.Nullable;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class TransactionDltListener {

    private final DltReplayClaimService dltReplayClaimService;
    private final ObjectMapper objectMapper;
    private final FraudMetrics fraudMetrics;
    private static final Logger log = LoggerFactory.getLogger(TransactionDltListener.class);

    public TransactionDltListener(DltReplayClaimService dltReplayClaimService, ObjectMapper objectMapper, FraudMetrics fraudMetrics) {
        this.dltReplayClaimService = dltReplayClaimService;
        this.objectMapper = objectMapper;
        this.fraudMetrics = fraudMetrics;
    }

    @KafkaListener(
            topics = "fraud-transactions.DLT",
            containerFactory = "dltFactory"
    )
    public void listen(@Payload String data, @Header(name="replay-attempt-id", required = false) @Nullable String attemptId) {

        try {
            fraudMetrics.recordDltRecordReceived();
        } catch(RuntimeException e) {
            log.atError()
                    .addKeyValue("event", "METRIC_RECORDING_FAILED")
                    .setCause(e)
                    .log("Failed to record DLT record received metric");
        }

        TransactionRequestDto transactionRequestDto = parseTransaction(data);

        String transactionId = transactionRequestDto.getTransactionId();

        if (transactionId == null || transactionId.isBlank()) {
            throw new IllegalArgumentException("DLT transaction is missing a transaction ID");
        }

        if (attemptId == null) {
            return;
        }

        dltReplayClaimService.markFailed(transactionId, attemptId);


    }

    private TransactionRequestDto parseTransaction(String data) {
        try {
            return objectMapper.readValue(data, TransactionRequestDto.class);
        } catch(JacksonException exception) {
            throw new IllegalArgumentException("Invalid transaction JSON in DLT message", exception);
        }
    }
}
