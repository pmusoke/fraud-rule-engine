package com.fraudengine.fraudruleengine.kafka;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.exception.TransactionValidationException;
import com.fraudengine.fraudruleengine.service.TransactionService;
import jakarta.annotation.Nullable;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import jakarta.validation.Validator;

import jakarta.validation.ConstraintViolation;
import java.util.Set;

import tools.jackson.core.JacksonException;

import java.time.Instant;

@Component
public class TransactionKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(TransactionKafkaListener.class);

    // declaring objectMapper
    private final ObjectMapper objectMapper;
    private final TransactionService transactionService;
    private final Validator validator;

    public TransactionKafkaListener(ObjectMapper objectMapper, TransactionService transactionService, Validator validator) {
        this.objectMapper = objectMapper;
        this.transactionService = transactionService;
        this.validator = validator;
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

        // checks the DTO against its validation annotations
        Set<ConstraintViolation<TransactionRequestDto>> violations = validator.validate(transactionRequestDto);

        if(!violations.isEmpty()) {
            violations.forEach(violation -> {
                log.atWarn()
                        .addKeyValue("event", "TRANSACTION_VALIDATION_FAILED")
                        .addKeyValue("source", "KAFKA")
                        .addKeyValue("field", violation.getPropertyPath().toString())
                        .addKeyValue("reason", violation.getMessage())
                        .log("Kafka transaction validation failed");
            });

            throw new TransactionValidationException("Kafka transaction failed validation");
        }

        Instant receivedAt = Instant.now();

        transactionService.createTransaction(transactionRequestDto, receivedAt, attemptId);

        log.info("Transaction processing returned from service: transactionId={}", transactionRequestDto.getTransactionId());
    }
}
