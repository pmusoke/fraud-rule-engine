package com.fraudengine.fraudruleengine.record;

import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;

public record TransactionCreationResultRecord(TransactionResponseDto transactionResponseDto, boolean newlyCreated) {
}
