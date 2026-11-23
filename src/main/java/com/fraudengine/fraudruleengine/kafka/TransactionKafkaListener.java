package com.fraudengine.fraudruleengine.kafka;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.service.TransactionService;
import jakarta.annotation.Nullable;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import tools.jackson.core.JacksonException;

import java.time.Instant;

@Component
public class TransactionKafkaListener {

    // declaring objectMapper
    private final ObjectMapper objectMapper;
    private final TransactionService transactionService;

    public TransactionKafkaListener(ObjectMapper objectMapper, TransactionService transactionService) {
        this.objectMapper = objectMapper;
        this.transactionService = transactionService;
    }

    // Listener for transactions published to kafka, to the fraud-transactions topic
    // use the factory listener container for consumer management and error handling
    @KafkaListener(
            topics = "fraud-transactions",
            containerFactory = "factory"
    )
    void listener(@Payload String data, @Header(name = "replay-attempt-id", required = false) @Nullable String attemptId) throws JacksonException {
        //payload string data - due to the string deserialiser, the kakfa records value arrives as a Json string
        //Header - the sticker, containing the replay attempt id. attempt id can be null


        // converting the string received into a transactionRequestDto via objectMapper
        TransactionRequestDto transactionRequestDto = objectMapper.readValue(data, TransactionRequestDto.class);

        Instant receivedAt = Instant.now();

        transactionService.createTransaction(transactionRequestDto, receivedAt, attemptId);

        System.out.println("Listener received: " + transactionRequestDto.getTransactionId());
    }
}
