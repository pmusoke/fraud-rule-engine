package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.record.TransactionCreationResultRecord;

import java.time.Instant;

public interface TransactionService {

    TransactionCreationResultRecord createTransaction(TransactionRequestDto transactionRequestDto, Instant receivedAt);

    TransactionCreationResultRecord createTransaction(TransactionRequestDto transactionRequestDto, Instant receivedAt, String replayAttemptId);

    boolean isSameTransaction(Transaction existing, TransactionRequestDto incoming);


}
