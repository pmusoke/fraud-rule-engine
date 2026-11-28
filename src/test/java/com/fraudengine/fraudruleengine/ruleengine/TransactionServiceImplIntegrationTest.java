package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.enums.*;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.models.*;
import com.fraudengine.fraudruleengine.repository.*;
import com.fraudengine.fraudruleengine.service.TransactionService;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.springframework.dao.DataIntegrityViolationException;

import com.fraudengine.fraudruleengine.exception.TransactionConflictException;

import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TransactionServiceImplIntegrationTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private TransactionEvaluationRepository transactionEvaluationRepository;

    @Autowired
    private EvaluationRuleResultRepository evaluationRuleResultRepository;

    @Autowired
    private RuleRepository ruleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private static final String TRANSACTION_ID = "TXN-INTEGRATION-001";
    private static final String SECOND_TRANSACTION_ID = "TXN-INTEGRATION-002";

    private final List<Long> createdRuleIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {

        deleteTestTransaction(TRANSACTION_ID);
        deleteTestTransaction(SECOND_TRANSACTION_ID);

        for (Long ruleId : createdRuleIds) {
            ruleRepository.deleteById(ruleId);
        }

        createdRuleIds.clear();
    }

    private void deleteTestTransaction(String transactionId) {

        // Delete associated rule results.
        for (EvaluationRuleResult result : evaluationRuleResultRepository.findAll()) {

            if (transactionId.equals(
                    result.getTransactionEvaluation()
                            .getTransaction()
                            .getTransactionId())) {

                evaluationRuleResultRepository.deleteById(result.getId());
            }
        }

        // Delete associated evaluations.
        for (TransactionEvaluation evaluation : transactionEvaluationRepository.findAll()) {

            if (transactionId.equals(
                    evaluation.getTransaction().getTransactionId())) {

                transactionEvaluationRepository.deleteById(evaluation.getId());
            }
        }

        // Delete the transaction.
        transactionRepository.findTransactionByTransactionId(transactionId)
                .ifPresent(transactionRepository::delete);
    }

    @Test
    void shouldPersistTransactionAndEvaluation() {

        // Arrange
        Rule savedRule = createTestRule();

        TransactionRequestDto request = createTestTransaction();

        // Act
        var response = transactionService.createTransaction(
                request,
                Instant.parse("2026-11-24T10:00:01Z")
        );

        // Assert
        assertTrue(response.newlyCreated());

        Transaction savedTransaction = transactionRepository
                .findTransactionByTransactionId(TRANSACTION_ID)
                .orElseThrow();

        assertEquals(
                EvaluationStatus.COMPLETED,
                savedTransaction.getEvaluationStatus()
        );

        List<TransactionEvaluation> evaluations = new ArrayList<>();

        for (TransactionEvaluation evaluation : transactionEvaluationRepository.findAll()) {

            if (savedTransaction.getTransactionId().equals(evaluation.getTransaction().getTransactionId())) {

                evaluations.add(evaluation);
            }
        }

        assertEquals(1, evaluations.size());

        TransactionEvaluation evaluation = evaluations.get(0);

        assertEquals(70L, evaluation.getFraudScore());
        assertTrue(evaluation.isFlagged());

        assertEquals(
                DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                evaluation.getDecisionReason()
        );

        List<EvaluationRuleResult> ruleResults =
                evaluationRuleResultRepository.findAll()
                        .stream()
                        .filter(result ->
                                evaluation.getId().equals(
                                        result.getTransactionEvaluation().getId()))
                        .toList();

        assertEquals(1, ruleResults.size());

        EvaluationRuleResult ruleResult = ruleResults.get(0);

        assertTrue(ruleResult.isMatched());
        assertEquals(70, ruleResult.getWeightApplied());
        assertEquals(savedRule.getId(), ruleResult.getRule().getId());
        assertEquals(1, ruleResult.getRuleVersionNumber());
        assertNotNull(ruleResult.getRuleSnapshot());
    }

    @Test
    void shouldPersistFraudScoreExceedingIntegerMaxValue() {

        // Safety check
        assertEquals(
                "frauddb_test",
                jdbcTemplate.queryForObject(
                        "SELECT current_database()", String.class)
        );

        assertTrue(
                ruleRepository.findRulesByActive(true).isEmpty(),
                "This test requires an empty set of active rules"
        );

        // Arrange
        Rule firstRule = new Rule(
                "Integration Test - High Weight Rule One",
                RuleType.SOFT,
                2_000_000_000,
                true,
                new Condition("amount", "GT", 25000)
        );

        Rule secondRule = new Rule(
                "Integration Test - High Weight Rule Two",
                RuleType.SOFT,
                500_000_000,
                true,
                new Condition("amount", "GT", 25000)
        );

        for (Rule rule : List.of(firstRule, secondRule)) {

            rule.setCreatedAt(OffsetDateTime.now());
            rule.setCreatedBy("integration-test");
            rule.setUpdatedAt(OffsetDateTime.now());
            rule.setUpdatedBy("integration-test");

            Rule savedRule = ruleRepository.saveAndFlush(rule);

            createdRuleIds.add(savedRule.getId());
        }

        TransactionRequestDto request = createTestTransaction();

        // Act
        var response = transactionService.createTransaction(
                request,
                Instant.parse("2026-11-24T10:00:01Z")
        );

        // Assert transaction processing
        assertTrue(response.newlyCreated());

        Transaction savedTransaction = transactionRepository
                .findTransactionByTransactionId(TRANSACTION_ID)
                .orElseThrow();

        assertEquals(
                EvaluationStatus.COMPLETED,
                savedTransaction.getEvaluationStatus()
        );

        // Retrieve the persisted evaluation
        List<TransactionEvaluation> evaluations =
                transactionEvaluationRepository.findAll()
                        .stream()
                        .filter(evaluation ->
                                TRANSACTION_ID.equals(
                                        evaluation.getTransaction()
                                                .getTransactionId()))
                        .toList();

        assertEquals(1, evaluations.size());

        TransactionEvaluation evaluation = evaluations.get(0);

        assertEquals(2_500_000_000L, evaluation.getFraudScore());

        assertTrue(evaluation.isFlagged());

        assertEquals(
                DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                evaluation.getDecisionReason()
        );

        // Independently verify the raw PostgreSQL value
        Long databaseScore = jdbcTemplate.queryForObject(
                """
                SELECT fraud_score
                FROM transaction_evaluations
                WHERE id = ?
                """,
                Long.class,
                evaluation.getId()
        );

        assertEquals(2_500_000_000L, databaseScore);

        // Verify individual rule results
        List<EvaluationRuleResult> ruleResults =
                evaluationRuleResultRepository.findAll()
                        .stream()
                        .filter(result ->
                                evaluation.getId().equals(
                                        result.getTransactionEvaluation()
                                                .getId()))
                        .toList();

        assertEquals(2, ruleResults.size());

        assertTrue(
                ruleResults.stream()
                        .allMatch(EvaluationRuleResult::isMatched)
        );

        List<Integer> appliedWeights = ruleResults.stream()
                .map(EvaluationRuleResult::getWeightApplied)
                .sorted()
                .toList();

        assertEquals(
                List.of(500_000_000, 2_000_000_000),
                appliedWeights
        );
    }

    @Test
    void shouldNotPersistDuplicateTransaction() {

        // Arrange
        createTestRule();

        TransactionRequestDto request = createTestTransaction();

        Instant firstReceivedAt =
                Instant.parse("2026-11-24T10:00:01Z");

        Instant secondReceivedAt =
                Instant.parse("2026-11-24T10:00:05Z");

        long initialTransactionCount = transactionRepository.count();

        long initialEvaluationCount = transactionEvaluationRepository.count();

        long initialRuleResultCount = evaluationRuleResultRepository.count();

        // Act - first submission
        var firstResponse = transactionService.createTransaction(request, firstReceivedAt);

        // Assert - first submission
        assertTrue(firstResponse.newlyCreated());

        assertEquals(initialTransactionCount + 1, transactionRepository.count());

        assertEquals(initialEvaluationCount + 1, transactionEvaluationRepository.count());

        assertEquals(initialRuleResultCount + 1, evaluationRuleResultRepository.count());

        // Act - second submission
        var secondResponse = transactionService.createTransaction(request, secondReceivedAt);

        // Assert - second submission
        assertFalse(secondResponse.newlyCreated());

        assertEquals(initialTransactionCount + 1, transactionRepository.count());

        assertEquals(initialEvaluationCount + 1, transactionEvaluationRepository.count());

        assertEquals(initialRuleResultCount + 1, evaluationRuleResultRepository.count());

        Transaction savedTransaction = transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).orElseThrow();

        assertEquals(firstReceivedAt, savedTransaction.getReceivedAt());

        assertEquals(EvaluationStatus.COMPLETED, savedTransaction.getEvaluationStatus());
    }

    @Test
    void shouldNotPersistConcurrentDuplicateTransactions() throws Exception {

        // Arrange
        createTestRule();

        TransactionRequestDto firstRequest = createTestTransaction();
        TransactionRequestDto secondRequest = createTestTransaction();

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();
        long initialEvaluationCount = transactionEvaluationRepository.count();
        long initialRuleResultCount = evaluationRuleResultRepository.count();

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch startLatch = new CountDownLatch(1);

        try {

            // Act
            Future<Boolean> first = executor.submit(() -> {

                startLatch.await();

                return transactionService.createTransaction(firstRequest, receivedAt).newlyCreated();
            });

            Future<Boolean> second = executor.submit(() -> {

                startLatch.await();

                return transactionService.createTransaction(secondRequest, receivedAt).newlyCreated();
            });

            startLatch.countDown();

            int newlyCreatedCount = 0;
            int duplicateCount = 0;
            int constraintViolationCount = 0;

            for (Future<Boolean> future : List.of(first, second)) {

                try {

                    boolean newlyCreated = future.get(10, TimeUnit.SECONDS);

                    if (newlyCreated) {
                        newlyCreatedCount++;
                    } else {
                        duplicateCount++;
                    }

                } catch (ExecutionException exception) {

                    if (exception.getCause() instanceof DataIntegrityViolationException) {
                        constraintViolationCount++;
                    } else {
                        throw exception;
                    }
                }
            }

            // Assert
            assertEquals(1, newlyCreatedCount);
            assertEquals(1, duplicateCount + constraintViolationCount);

            assertEquals(initialTransactionCount + 1, transactionRepository.count());

            assertEquals(initialEvaluationCount + 1, transactionEvaluationRepository.count());

            assertEquals(initialRuleResultCount + 1, evaluationRuleResultRepository.count());

            Transaction savedTransaction = transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).orElseThrow();

            assertEquals(EvaluationStatus.COMPLETED, savedTransaction.getEvaluationStatus());

            System.out.println("New transactions: " + newlyCreatedCount);
            System.out.println("Duplicates: " + duplicateCount);
            System.out.println("Constraint violations: " + constraintViolationCount);

        } finally {

            executor.shutdownNow();

            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void shouldNotPersistConcurrentConflictingTransactions() throws Exception {

        // Arrange
        createTestRule();

        TransactionRequestDto firstRequest = createTestTransaction();
        TransactionRequestDto secondRequest = createTestTransaction();

        secondRequest.setAmount(new BigDecimal("50000.00"));

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();
        long initialEvaluationCount = transactionEvaluationRepository.count();
        long initialRuleResultCount = evaluationRuleResultRepository.count();

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch startLatch = new CountDownLatch(1);

        try {

            // Act
            Future<Boolean> first = executor.submit(() -> {

                startLatch.await();

                return transactionService
                        .createTransaction(firstRequest, receivedAt)
                        .newlyCreated();
            });

            Future<Boolean> second = executor.submit(() -> {

                startLatch.await();

                return transactionService
                        .createTransaction(secondRequest, receivedAt)
                        .newlyCreated();
            });

            startLatch.countDown();

            int newlyCreatedCount = 0;
            int conflictCount = 0;
            int constraintViolationCount = 0;

            BigDecimal successfulAmount = null;

            for (Future<Boolean> future : List.of(first, second)) {

                try {

                    boolean newlyCreated = future.get(10, TimeUnit.SECONDS);

                    assertTrue(newlyCreated, "Conflicting transactions must not be treated as identical");

                    newlyCreatedCount++;

                    if (future == first) {
                        successfulAmount = firstRequest.getAmount();
                    } else {
                        successfulAmount = secondRequest.getAmount();
                    }

                } catch (ExecutionException exception) {

                    if (exception.getCause() instanceof TransactionConflictException) {

                        conflictCount++;

                    } else if (exception.getCause() instanceof DataIntegrityViolationException) {

                        constraintViolationCount++;

                    } else {

                        throw exception;
                    }
                }
            }

            // Assert
            assertEquals(1, newlyCreatedCount);

            assertEquals(1, conflictCount + constraintViolationCount);

            assertEquals(initialTransactionCount + 1, transactionRepository.count());

            assertEquals(initialEvaluationCount + 1, transactionEvaluationRepository.count());

            assertEquals(initialRuleResultCount + 1, evaluationRuleResultRepository.count());

            Transaction savedTransaction = transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).orElseThrow();

            assertNotNull(successfulAmount);

            assertEquals(0, successfulAmount.compareTo(savedTransaction.getAmount()));

            assertEquals(EvaluationStatus.COMPLETED, savedTransaction.getEvaluationStatus());

            System.out.println("New transactions: " + newlyCreatedCount);
            System.out.println("Transaction conflicts: " + conflictCount);
            System.out.println("Constraint violations: " + constraintViolationCount);
            System.out.println("Persisted amount: " + savedTransaction.getAmount());

        } finally {

            executor.shutdownNow();

            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void shouldProcessConcurrentDistinctTransactions() throws Exception {

        // Arrange
        createTestRule();

        TransactionRequestDto firstRequest = createTestTransaction();
        TransactionRequestDto secondRequest = createTestTransaction();

        secondRequest.setTransactionId(SECOND_TRANSACTION_ID);
        secondRequest.setAmount(new BigDecimal("15000.00"));

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();
        long initialEvaluationCount = transactionEvaluationRepository.count();
        long initialRuleResultCount = evaluationRuleResultRepository.count();

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch startLatch = new CountDownLatch(1);

        try {

            // Act
            Future<Boolean> first = executor.submit(() -> {

                startLatch.await();

                return transactionService.createTransaction(firstRequest, receivedAt).newlyCreated();
            });

            Future<Boolean> second = executor.submit(() -> {

                startLatch.await();

                return transactionService.createTransaction(secondRequest, receivedAt).newlyCreated();
            });

            startLatch.countDown();

            // Assert - both submissions succeed.
            assertTrue(first.get(10, TimeUnit.SECONDS));
            assertTrue(second.get(10, TimeUnit.SECONDS));

            assertEquals(initialTransactionCount + 2, transactionRepository.count());

            assertEquals(initialEvaluationCount + 2, transactionEvaluationRepository.count());

            assertEquals(initialRuleResultCount + 2, evaluationRuleResultRepository.count());

            Transaction firstTransaction = transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).orElseThrow();

            Transaction secondTransaction = transactionRepository.findTransactionByTransactionId(SECOND_TRANSACTION_ID).orElseThrow();

            assertEquals(EvaluationStatus.COMPLETED, firstTransaction.getEvaluationStatus());

            assertEquals(EvaluationStatus.COMPLETED, secondTransaction.getEvaluationStatus());

            assertEquals(0, firstRequest.getAmount().compareTo(firstTransaction.getAmount()));

            assertEquals(0, secondRequest.getAmount().compareTo(secondTransaction.getAmount()));

            // Retrieve the individual evaluations.
            TransactionEvaluation firstEvaluation = null;
            TransactionEvaluation secondEvaluation = null;

            for (TransactionEvaluation evaluation : transactionEvaluationRepository.findAll()) {

                String transactionId = evaluation.getTransaction().getTransactionId();

                if (TRANSACTION_ID.equals(transactionId)) {
                    assertNull(firstEvaluation);
                    firstEvaluation = evaluation;
                }

                if (SECOND_TRANSACTION_ID.equals(transactionId)) {
                    assertNull(secondEvaluation);
                    secondEvaluation = evaluation;
                }
            }

            assertNotNull(firstEvaluation);
            assertNotNull(secondEvaluation);

            // Verify the first transaction's evaluation.
            assertEquals(70L, firstEvaluation.getFraudScore());
            assertTrue(firstEvaluation.isFlagged());

            assertEquals(DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                    firstEvaluation.getDecisionReason());

            // Verify the second transaction's evaluation.
            assertEquals(0L, secondEvaluation.getFraudScore());
            assertFalse(secondEvaluation.isFlagged());

            assertEquals(DecisionReason.BELOW_THRESHOLD, secondEvaluation.getDecisionReason());

            System.out.println("First transaction score: " + firstEvaluation.getFraudScore());

            System.out.println("Second transaction score: " + secondEvaluation.getFraudScore());

        } finally {

            executor.shutdownNow();

            assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void shouldNotModifyRuleWhenEvaluatingTransaction() {

        // Arrange
        Rule savedRule = createTestRule();

        Long originalLockVersion = savedRule.getLockVersion();

        TransactionRequestDto request = createTestTransaction();

        // Act
        transactionService.createTransaction(
                request,
                Instant.parse("2026-11-24T10:00:01Z")
        );

        // Retrieve the rule again from PostgreSQL.
        Rule ruleAfterEvaluation = ruleRepository.findById(savedRule.getId()).orElseThrow();

        // Diagnostic output
        System.out.println("Original lock version: " + originalLockVersion);

        System.out.println("Lock version after evaluation: " + ruleAfterEvaluation.getLockVersion());

        // Assert
        assertEquals(originalLockVersion, ruleAfterEvaluation.getLockVersion(), "Evaluating a transaction should not modify the rule"
        );
    }

    @Test
    void shouldRollBackTransactionWhenRuleEvaluationFails() {

        // Arrange
        Rule savedRule = createTestRule();

        Condition invalidCondition = new Condition(
                "amount", "INVALID_OPERATOR", 25000);

        savedRule.setConditions(invalidCondition);

        ruleRepository.saveAndFlush(savedRule);

        TransactionRequestDto request = createTestTransaction();

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();

        long initialEvaluationCount = transactionEvaluationRepository.count();

        long initialRuleResultCount = evaluationRuleResultRepository.count();

        // Act
        RuleEvaluationException exception = assertThrows(
                RuleEvaluationException.class,
                () -> transactionService.createTransaction(request, receivedAt)
        );

        // Assert
        assertInstanceOf(
                IllegalArgumentException.class,
                exception.getCause()
        );

        assertEquals(
                "Unsupported comparison operator: INVALID_OPERATOR",
                exception.getCause().getMessage()
        );

        // Verify that the transaction was rolled back.
        assertTrue(
                transactionRepository
                        .findTransactionByTransactionId(TRANSACTION_ID)
                        .isEmpty()
        );

        assertEquals(
                initialTransactionCount,
                transactionRepository.count()
        );

        assertEquals(
                initialEvaluationCount,
                transactionEvaluationRepository.count()
        );

        assertEquals(
                initialRuleResultCount,
                evaluationRuleResultRepository.count()
        );
    }

    @Test
    void shouldSuccessfullyProcessTransactionAfterPreviousEvaluationFailure() {

        // Arrange
        Rule savedRule = createTestRule();

        Condition invalidCondition = new Condition(
                "amount", "INVALID_OPERATOR", 25000);

        savedRule.setConditions(invalidCondition);

        ruleRepository.saveAndFlush(savedRule);

        TransactionRequestDto request = createTestTransaction();

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();

        long initialEvaluationCount = transactionEvaluationRepository.count();

        long initialRuleResultCount = evaluationRuleResultRepository.count();

        // Act - first attempt
        assertThrows(
                RuleEvaluationException.class,
                () -> transactionService.createTransaction(request, receivedAt)
        );

        // Assert - first attempt
        assertTrue(
                transactionRepository
                        .findTransactionByTransactionId(TRANSACTION_ID)
                        .isEmpty()
        );

        assertEquals(initialTransactionCount, transactionRepository.count());

        assertEquals(initialEvaluationCount, transactionEvaluationRepository.count());

        assertEquals(initialRuleResultCount, evaluationRuleResultRepository.count());

        // Arrange - correct the invalid rule
        Rule ruleToCorrect = ruleRepository
                .findById(savedRule.getId())
                .orElseThrow();

        Condition validCondition = new Condition(
                "amount", "GT", 25000);

        ruleToCorrect.setConditions(validCondition);

        ruleRepository.saveAndFlush(ruleToCorrect);

        // Act - second attempt
        var response = transactionService.createTransaction(
                request, receivedAt);

        // Assert - second attempt
        assertTrue(response.newlyCreated());

        assertEquals(initialTransactionCount + 1, transactionRepository.count());

        assertEquals(initialEvaluationCount + 1, transactionEvaluationRepository.count());

        assertEquals(initialRuleResultCount + 1, evaluationRuleResultRepository.count());

        Transaction savedTransaction = transactionRepository
                .findTransactionByTransactionId(TRANSACTION_ID)
                .orElseThrow();

        assertEquals(
                EvaluationStatus.COMPLETED,
                savedTransaction.getEvaluationStatus()
        );

        TransactionEvaluation savedEvaluation = null;

        for (TransactionEvaluation evaluation :
                transactionEvaluationRepository.findAll()) {

            if (TRANSACTION_ID.equals(
                    evaluation.getTransaction().getTransactionId())) {

                assertNull(savedEvaluation);

                savedEvaluation = evaluation;
            }
        }

        assertNotNull(savedEvaluation);

        assertEquals(70L, savedEvaluation.getFraudScore());

        assertTrue(savedEvaluation.isFlagged());

        assertEquals(
                DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                savedEvaluation.getDecisionReason()
        );
    }

    @Test
    void shouldRollBackTransactionWhenRuleResultPersistenceFails() {

        // Safety check - only modify the test database.
        assertEquals(
                "frauddb_test",
                jdbcTemplate.queryForObject(
                        "SELECT current_database()", String.class)
        );

        // Arrange
        createTestRule();

        TransactionRequestDto request = createTestTransaction();

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");

        long initialTransactionCount = transactionRepository.count();

        long initialEvaluationCount = transactionEvaluationRepository.count();

        long initialRuleResultCount = evaluationRuleResultRepository.count();

        // Temporarily introduce a database constraint.
        jdbcTemplate.execute("""
            ALTER TABLE evaluation_rule_results
            ADD CONSTRAINT test_reject_weight_70
            CHECK (weight_applied <> 70) NOT VALID
            """);

        try {

            // Act
            DataIntegrityViolationException exception = assertThrows(
                    DataIntegrityViolationException.class,
                    () -> transactionService.createTransaction(
                            request, receivedAt)
            );

            // Assert - verify the intended database failure.
            SQLException sqlException = assertInstanceOf(
                    SQLException.class,
                    exception.getMostSpecificCause()
            );

            assertEquals("23514", sqlException.getSQLState());

            assertTrue(
                    sqlException.getMessage()
                            .contains("test_reject_weight_70")
            );

            // Verify that the transaction was rolled back.
            assertTrue(
                    transactionRepository
                            .findTransactionByTransactionId(TRANSACTION_ID)
                            .isEmpty()
            );

            assertEquals(
                    initialTransactionCount,
                    transactionRepository.count()
            );

            assertEquals(
                    initialEvaluationCount,
                    transactionEvaluationRepository.count()
            );

            assertEquals(
                    initialRuleResultCount,
                    evaluationRuleResultRepository.count()
            );

        } finally {

            // Restore the original database schema.
            jdbcTemplate.execute("""
                ALTER TABLE evaluation_rule_results
                DROP CONSTRAINT IF EXISTS test_reject_weight_70
                """);
        }
    }



    @Test
    void shouldRecordFlaggedEvaluationMetricsOnlyAfterCommit() {
        // Arrange
        createTestRule();
        TransactionRequestDto request = createTestTransaction();
        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        double initialEvaluated = meterRegistry.get("fraud.transactions.evaluated").counter().count();
        double initialFlagged = meterRegistry.get("fraud.transactions.flagged").counter().count();
        double initialUnflagged = meterRegistry.get("fraud.transactions.unflagged").counter().count();
        double initialDuplicates = meterRegistry.get("fraud.transactions.duplicates").counter().count();
        long initialTimerCount = meterRegistry.get("fraud.evaluation.duration").timer().count();

        // Act
        transactionTemplate.executeWithoutResult(status -> {
            var response = transactionService.createTransaction(request, receivedAt);
            assertTrue(response.newlyCreated());
            assertEquals(EvaluationStatus.COMPLETED,
                    response.transactionResponseDto().getEvaluationStatus());

            // Evaluation has returned, but the outer transaction has not committed.
            assertEquals(initialEvaluated,
                    meterRegistry.get("fraud.transactions.evaluated").counter().count());
            assertEquals(initialFlagged,
                    meterRegistry.get("fraud.transactions.flagged").counter().count());
            assertEquals(initialUnflagged,
                    meterRegistry.get("fraud.transactions.unflagged").counter().count());
            assertEquals(initialDuplicates,
                    meterRegistry.get("fraud.transactions.duplicates").counter().count());
            assertEquals(initialTimerCount,
                    meterRegistry.get("fraud.evaluation.duration").timer().count());
        });

        // Assert
        assertEquals(EvaluationStatus.COMPLETED, transactionRepository
                .findTransactionByTransactionId(TRANSACTION_ID).orElseThrow().getEvaluationStatus());
        assertEquals(initialEvaluated + 1.0,
                meterRegistry.get("fraud.transactions.evaluated").counter().count());
        assertEquals(initialFlagged + 1.0,
                meterRegistry.get("fraud.transactions.flagged").counter().count());
        assertEquals(initialUnflagged,
                meterRegistry.get("fraud.transactions.unflagged").counter().count());
        assertEquals(initialDuplicates,
                meterRegistry.get("fraud.transactions.duplicates").counter().count());
        assertEquals(initialTimerCount + 1L,
                meterRegistry.get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldRecordUnflaggedEvaluationMetricsOnlyAfterCommit() {
        // Arrange
        createTestRule();
        TransactionRequestDto request = createTestTransaction();
        request.setAmount(new BigDecimal("15000.00"));
        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        double initialEvaluated = meterRegistry.get("fraud.transactions.evaluated").counter().count();
        double initialFlagged = meterRegistry.get("fraud.transactions.flagged").counter().count();
        double initialUnflagged = meterRegistry.get("fraud.transactions.unflagged").counter().count();
        double initialDuplicates = meterRegistry.get("fraud.transactions.duplicates").counter().count();
        long initialTimerCount = meterRegistry.get("fraud.evaluation.duration").timer().count();

        // Act
        transactionTemplate.executeWithoutResult(status -> {
            var response = transactionService.createTransaction(request, receivedAt);
            assertTrue(response.newlyCreated());
            assertEquals(EvaluationStatus.COMPLETED,
                    response.transactionResponseDto().getEvaluationStatus());

            // Evaluation has returned, but the outer transaction has not committed.
            assertEquals(initialEvaluated,
                    meterRegistry.get("fraud.transactions.evaluated").counter().count());
            assertEquals(initialFlagged,
                    meterRegistry.get("fraud.transactions.flagged").counter().count());
            assertEquals(initialUnflagged,
                    meterRegistry.get("fraud.transactions.unflagged").counter().count());
            assertEquals(initialDuplicates,
                    meterRegistry.get("fraud.transactions.duplicates").counter().count());
            assertEquals(initialTimerCount,
                    meterRegistry.get("fraud.evaluation.duration").timer().count());
        });

        // Assert
        assertEquals(EvaluationStatus.COMPLETED, transactionRepository
                .findTransactionByTransactionId(TRANSACTION_ID).orElseThrow().getEvaluationStatus());
        assertEquals(initialEvaluated + 1.0,
                meterRegistry.get("fraud.transactions.evaluated").counter().count());
        assertEquals(initialFlagged,
                meterRegistry.get("fraud.transactions.flagged").counter().count());
        assertEquals(initialUnflagged + 1.0,
                meterRegistry.get("fraud.transactions.unflagged").counter().count());
        assertEquals(initialDuplicates,
                meterRegistry.get("fraud.transactions.duplicates").counter().count());
        assertEquals(initialTimerCount + 1L,
                meterRegistry.get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldNotRecordSuccessfulEvaluationMetricsWhenOuterTransactionRollsBack() {
        // Arrange
        createTestRule();
        TransactionRequestDto request = createTestTransaction();
        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        long initialTransactionCount = transactionRepository.count();
        long initialEvaluationCount = transactionEvaluationRepository.count();
        long initialRuleResultCount = evaluationRuleResultRepository.count();

        double initialEvaluated = meterRegistry.get("fraud.transactions.evaluated").counter().count();
        double initialFlagged = meterRegistry.get("fraud.transactions.flagged").counter().count();
        double initialUnflagged = meterRegistry.get("fraud.transactions.unflagged").counter().count();
        double initialDuplicates = meterRegistry.get("fraud.transactions.duplicates").counter().count();
        long initialTimerCount = meterRegistry.get("fraud.evaluation.duration").timer().count();

        // Act
        transactionTemplate.executeWithoutResult(status -> {
            var response = transactionService.createTransaction(request, receivedAt);
            assertTrue(response.newlyCreated());
            assertEquals(EvaluationStatus.COMPLETED,
                    response.transactionResponseDto().getEvaluationStatus());
            status.setRollbackOnly();
        });

        // Assert
        assertTrue(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).isEmpty());
        assertEquals(initialTransactionCount, transactionRepository.count());
        assertEquals(initialEvaluationCount, transactionEvaluationRepository.count());
        assertEquals(initialRuleResultCount, evaluationRuleResultRepository.count());
        assertEquals(initialEvaluated,
                meterRegistry.get("fraud.transactions.evaluated").counter().count());
        assertEquals(initialFlagged,
                meterRegistry.get("fraud.transactions.flagged").counter().count());
        assertEquals(initialUnflagged,
                meterRegistry.get("fraud.transactions.unflagged").counter().count());
        assertEquals(initialDuplicates,
                meterRegistry.get("fraud.transactions.duplicates").counter().count());
        assertEquals(initialTimerCount,
                meterRegistry.get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldRecordDuplicateMetricWithoutRecordingAnotherEvaluation() {
        // Arrange
        createTestRule();
        TransactionRequestDto request = createTestTransaction();
        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");
        assertTrue(transactionService.createTransaction(request, receivedAt).newlyCreated());
        long initialTransactionCount = transactionRepository.count();
        long initialEvaluationCount = transactionEvaluationRepository.count();
        long initialRuleResultCount = evaluationRuleResultRepository.count();

        double initialEvaluated = meterRegistry.get("fraud.transactions.evaluated").counter().count();
        double initialFlagged = meterRegistry.get("fraud.transactions.flagged").counter().count();
        double initialUnflagged = meterRegistry.get("fraud.transactions.unflagged").counter().count();
        double initialDuplicates = meterRegistry.get("fraud.transactions.duplicates").counter().count();
        long initialTimerCount = meterRegistry.get("fraud.evaluation.duration").timer().count();

        // Act
        var response = transactionService.createTransaction(request, receivedAt.plusSeconds(4));

        // Assert
        assertFalse(response.newlyCreated());
        assertEquals(initialTransactionCount, transactionRepository.count());
        assertEquals(initialEvaluationCount, transactionEvaluationRepository.count());
        assertEquals(initialRuleResultCount, evaluationRuleResultRepository.count());
        assertEquals(initialEvaluated,
                meterRegistry.get("fraud.transactions.evaluated").counter().count());
        assertEquals(initialFlagged,
                meterRegistry.get("fraud.transactions.flagged").counter().count());
        assertEquals(initialUnflagged,
                meterRegistry.get("fraud.transactions.unflagged").counter().count());
        assertEquals(initialDuplicates + 1.0,
                meterRegistry.get("fraud.transactions.duplicates").counter().count());
        assertEquals(initialTimerCount,
                meterRegistry.get("fraud.evaluation.duration").timer().count());
    }

    private Rule createTestRule() {

        assertTrue(ruleRepository.findRulesByActive(true).isEmpty(),
                "This test requires an empty set of active rules");

        Condition condition = new Condition("amount", "GT", 25000);

        Rule rule = new Rule(
                "Integration Test - High Value Transaction",
                RuleType.SOFT,
                70,
                true,
                condition
        );

        rule.setCreatedAt(OffsetDateTime.now());
        rule.setCreatedBy("integration-test");
        rule.setUpdatedAt(OffsetDateTime.now());
        rule.setUpdatedBy("integration-test");

        Rule savedRule = ruleRepository.save(rule);

        createdRuleIds.add(savedRule.getId());

        return savedRule;
    }

    private TransactionRequestDto createTestTransaction() {

        TransactionRequestDto request = new TransactionRequestDto();

        request.setTransactionId(TRANSACTION_ID);
        request.setCustomerId("CUSTOMER-001");
        request.setAmount(new BigDecimal("30000.00"));
        request.setCurrency(Currency.ZAR);
        request.setTransactionType(TransactionType.TRANSFER);
        request.setTimestamp(Instant.parse("2026-11-24T10:00:00Z"));

        return request;
    }
}