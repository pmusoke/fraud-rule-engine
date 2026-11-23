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

@Component
public class TransactionDltListener {

    private final DltReplayClaimService dltReplayClaimService;
    private final ObjectMapper objectMapper;

    public TransactionDltListener(DltReplayClaimService dltReplayClaimService, ObjectMapper objectMapper) {
        this.dltReplayClaimService = dltReplayClaimService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = "fraud-transactions.DLT",
            containerFactory = "dltFactory"
    )
    public void listen(@Payload String data, @Header(name="replay-attempt-id", required = false) @Nullable String attemptId) {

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
