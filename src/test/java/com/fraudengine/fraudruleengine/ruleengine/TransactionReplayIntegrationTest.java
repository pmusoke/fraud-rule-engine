package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.enums.Currency;
import com.fraudengine.fraudruleengine.enums.EvaluationStatus;
import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.enums.TransactionType;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.repository.DltReplayRequestRepository;
import com.fraudengine.fraudruleengine.repository.TransactionRepository;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import com.fraudengine.fraudruleengine.service.TransactionService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@ActiveProfiles("test")
public class TransactionReplayIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private DltReplayRequestRepository dltReplayRequestRepository;

    @Autowired
    private DltReplayClaimService dltReplayClaimService;

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void shouldCompleteReplayClaimAfterSuccessfulTransactionEvaluation() {

        String replayAttemptId = "test-replay-attempt-001";

        TransactionRequestDto transactionDto = new TransactionRequestDto();

        transactionDto.setTransactionId("TXN-REPLAY-TEST-001");
        transactionDto.setCustomerId("CUSTOMER-001");
        transactionDto.setAmount(new BigDecimal("1500.00"));
        transactionDto.setCurrency(Currency.ZAR);
        transactionDto.setTransactionType(TransactionType.TRANSFER);
        transactionDto.setTimestamp(Instant.now());

        DltReplayRequest claim = new DltReplayRequest("TXN-REPLAY-TEST-001", 0, 14L, ReplayStatus.CLAIMED, Instant.now(), Instant.now(), null);

        DltReplayRequest savedClaim = dltReplayClaimService.claim(claim);

        dltReplayClaimService.assignReplayAttemptId(savedClaim.getId(), replayAttemptId);

        dltReplayClaimService.markPublished(savedClaim.getId());

        transactionService.createTransaction(transactionDto, Instant.now(), replayAttemptId);

        entityManager.flush();
        entityManager.clear();

        Transaction savedTransaction = transactionRepository.findTransactionByTransactionId("TXN-REPLAY-TEST-001").orElseThrow();

        DltReplayRequest updatedClaim = dltReplayRequestRepository.findById(savedClaim.getId()).orElseThrow();

        assertEquals(EvaluationStatus.COMPLETED, savedTransaction.getEvaluationStatus());

        assertEquals(ReplayStatus.COMPLETED, updatedClaim.getReplayStatus());



    }
}
