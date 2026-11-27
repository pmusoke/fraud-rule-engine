package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.TransactionResponseDto;
import com.fraudengine.fraudruleengine.enums.EvaluationStatus;
import com.fraudengine.fraudruleengine.exception.TransactionConflictException;
import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.record.TransactionCreationResultRecord;
import com.fraudengine.fraudruleengine.repository.TransactionRepository;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationService;
import com.fraudengine.fraudruleengine.service.TransactionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.fraudengine.fraudruleengine.mapper.TransactionMapper.mapToTransaction;
import static com.fraudengine.fraudruleengine.mapper.TransactionMapper.mapToTransactionResponseDto;

@Service
public class TransactionServiceImpl implements TransactionService {
    private final TransactionRepository transactionRepository;
    private final TransactionEvaluationService transactionEvaluationService;
    private final DltReplayClaimService dltReplayClaimService;
    private final FraudMetrics fraudMetrics;
    private static final Logger log = LoggerFactory.getLogger(TransactionServiceImpl.class);

    public TransactionServiceImpl(TransactionRepository transactionRepository, TransactionEvaluationService transactionEvaluationService, DltReplayClaimService dltReplayClaimService, FraudMetrics fraudMetrics) {
        this.transactionRepository = transactionRepository;
        this.transactionEvaluationService = transactionEvaluationService;
        this.dltReplayClaimService = dltReplayClaimService;
        this.fraudMetrics = fraudMetrics;
    }

    @Override
    @Transactional
    public TransactionCreationResultRecord createTransaction(TransactionRequestDto transactionRequestDto, Instant receivedAt) {
        return createTransaction(transactionRequestDto, receivedAt, null);
    }

    @Override
    @Transactional
    public TransactionCreationResultRecord createTransaction(TransactionRequestDto transactionRequestDto, Instant receivedAt, String replayAttemptId) {
        Optional<Transaction> existingTransaction = transactionRepository.findTransactionByTransactionId(transactionRequestDto.getTransactionId());

        if (existingTransaction.isPresent()) {
            Transaction existing = existingTransaction.get();
            boolean sameTransaction = isSameTransaction(existing, transactionRequestDto);

            if (sameTransaction) {
                try {
                    fraudMetrics.recordDuplicateTransaction();
                } catch (RuntimeException e) {
                    log.atError()
                            .addKeyValue("event", "METRIC_RECORDING_FAILED")
                            .setCause(e)
                            .log("Failed to record duplicate transaction metric");
                }


                if (existing.getEvaluationStatus() == EvaluationStatus.COMPLETED) {
                    dltReplayClaimService.markCompleted(existing.getTransactionId(), replayAttemptId);
                }

                TransactionResponseDto existingDto = mapToTransactionResponseDto(existing);
                boolean newlyCreated = false;
                return new TransactionCreationResultRecord(existingDto, newlyCreated);
            } else {
                throw new TransactionConflictException("Transaction ID already exists with different details");
            }

        }


        Transaction transaction = mapToTransaction(transactionRequestDto);
        transaction.setReceivedAt(receivedAt);
        Transaction savedTransaction = transactionRepository.save(transaction);

        transactionEvaluationService.evaluateTransaction(savedTransaction);

        dltReplayClaimService.markCompleted(savedTransaction.getTransactionId(), replayAttemptId);

        TransactionResponseDto savedTransactionDto = mapToTransactionResponseDto(savedTransaction);
        boolean newlyCreated = true;
        return new TransactionCreationResultRecord(savedTransactionDto, newlyCreated);


    }

    @Override
    public boolean isSameTransaction(Transaction existing, TransactionRequestDto incoming) {


        boolean customerIdMatch = Objects.equals(existing.getCustomerId(), incoming.getCustomerId());
        boolean amountMatch = existing.getAmount().compareTo(incoming.getAmount()) == 0;
        boolean currencyMatch = Objects.equals(existing.getCurrency(), incoming.getCurrency());
        boolean transactionTypeMatch = Objects.equals(existing.getTransactionType(), incoming.getTransactionType());
        boolean timestampMatch = Objects.equals(existing.getTimestamp(), incoming.getTimestamp());
        boolean deviceIdMatch = Objects.equals(existing.getDeviceId(), incoming.getDeviceId());
        boolean deviceTypeMatch = Objects.equals(existing.getDeviceType(), incoming.getDeviceType());
        boolean locationMatch = Objects.equals(existing.getLocation(), incoming.getLocation());
        boolean countryMatch = Objects.equals(existing.getCountry(), incoming.getCountry());
        boolean ipAddressMatch = Objects.equals(existing.getIpAddress(), incoming.getIpAddress());
        boolean merchantIdMatch = Objects.equals(existing.getMerchantId(), incoming.getMerchantId());
        boolean categoryMatch = Objects.equals(existing.getCategory(), incoming.getCategory());

        boolean sameTransaction;
        sameTransaction = customerIdMatch && amountMatch && currencyMatch && transactionTypeMatch && timestampMatch && deviceIdMatch
                && deviceTypeMatch && locationMatch && countryMatch && ipAddressMatch && merchantIdMatch && categoryMatch;

        return sameTransaction;
    }
}
