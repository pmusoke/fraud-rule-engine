package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;
import com.fraudengine.fraudruleengine.models.Transaction;


public class TransactionMapper {

    public static Transaction mapToTransaction(TransactionRequestDto transactionRequestDto) {

        Transaction transaction = new Transaction();

        transaction.setTransactionId(transactionRequestDto.getTransactionId());
        transaction.setCustomerId(transactionRequestDto.getCustomerId());
        transaction.setAmount(transactionRequestDto.getAmount());
        transaction.setCurrency(transactionRequestDto.getCurrency());
        transaction.setTransactionType(transactionRequestDto.getTransactionType());
        transaction.setTimestamp(transactionRequestDto.getTimestamp());
        transaction.setDeviceId(transactionRequestDto.getDeviceId());
        transaction.setDeviceType(transactionRequestDto.getDeviceType());
        transaction.setLocation(transactionRequestDto.getLocation());
        transaction.setCountry(transactionRequestDto.getCountry());
        transaction.setIpAddress(transactionRequestDto.getIpAddress());
        transaction.setMerchantId(transactionRequestDto.getMerchantId());
        transaction.setCategory(transactionRequestDto.getCategory());

        return transaction;
    }

    public static TransactionResponseDto mapToTransactionResponseDto(Transaction transaction) {

        TransactionResponseDto transactionResponseDto = new TransactionResponseDto();

        transactionResponseDto.setTransactionId(transaction.getTransactionId());
        transactionResponseDto.setReceivedAt(transaction.getReceivedAt());
        transactionResponseDto.setEvaluationStatus(transaction.getEvaluationStatus());

        return transactionResponseDto;
    }
}
