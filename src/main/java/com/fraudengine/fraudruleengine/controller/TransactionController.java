package com.fraudengine.fraudruleengine.controller;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;
import com.fraudengine.fraudruleengine.record.TransactionCreationResultRecord;
import com.fraudengine.fraudruleengine.service.TransactionService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {
    private final TransactionService transactionService;

    @Autowired
    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping
    public ResponseEntity<TransactionResponseDto> publish(@Valid @RequestBody TransactionRequestDto request) {

        Instant receivedAt = Instant.now();

        TransactionCreationResultRecord transactionCreationResultRecord = transactionService.createTransaction(request, receivedAt);

        if (transactionCreationResultRecord.newlyCreated()) {
            return ResponseEntity
                    .status(HttpStatus.CREATED)
                    .body(transactionCreationResultRecord.transactionResponseDto());
        }

        return ResponseEntity
                .status(HttpStatus.OK)
                .body(transactionCreationResultRecord.transactionResponseDto());

    }


}
