package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.*;
import com.fraudengine.fraudruleengine.enums.*;
import com.fraudengine.fraudruleengine.exception.TransactionEvaluationNotFoundException;
import com.fraudengine.fraudruleengine.models.*;
import com.fraudengine.fraudruleengine.repository.*;
import com.fraudengine.fraudruleengine.service.TransactionService;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationQueryService;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.*;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class TransactionEvaluationQueryIntegrationTest {

    private static final String TRANSACTION_ID = "TXN-QUERY-INTEGRATION-001";
    private static final String SECOND_ID = "TXN-QUERY-INTEGRATION-002";
    private static final String MISSING_ID = "TXN-QUERY-MISSING";
    private static final Instant RECEIVED_AT = Instant.parse("2026-11-25T10:00:01Z");

    @Autowired private TransactionService transactionService;
    @Autowired private TransactionEvaluationQueryService queryService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionEvaluationRepository transactionEvaluationRepository;
    @Autowired private EvaluationRuleResultRepository evaluationRuleResultRepository;
    @Autowired private RuleRepository ruleRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;

    private final List<Long> createdRuleIds = new ArrayList<>();
    private boolean safeDatabase;

    @BeforeEach
    void setUp() {
        assertEquals("frauddb_test", jdbcTemplate.queryForObject("SELECT current_database()", String.class));
        assertTrue(ruleRepository.findRulesByActive(true).isEmpty(), "Tests require no existing active rules");
        assertTrue(transactionRepository.findTransactionByTransactionId(TRANSACTION_ID).isEmpty());
        assertTrue(transactionRepository.findTransactionByTransactionId(SECOND_ID).isEmpty());
        safeDatabase = true;
    }

    @AfterEach
    void cleanUp() {
        if (!safeDatabase) return;
        // Delete dependent rows first, and only rows belonging to these fixtures.
        for (String transactionId : List.of(TRANSACTION_ID, SECOND_ID)) {
            jdbcTemplate.update("""
                    DELETE FROM evaluation_rule_results WHERE transaction_evaluation_id IN (
                        SELECT e.id FROM transaction_evaluations e JOIN transactions t
                        ON e.transaction_id = t.id WHERE t.transaction_id = ?)
                    """, transactionId);
            jdbcTemplate.update("""
                    DELETE FROM transaction_evaluations WHERE transaction_id IN (
                        SELECT id FROM transactions WHERE transaction_id = ?)
                    """, transactionId);
            jdbcTemplate.update("DELETE FROM transactions WHERE transaction_id = ?", transactionId);
        }
        for (Long ruleId : createdRuleIds) {
            ruleRepository.deleteById(ruleId);
        }
    }

    @Test
    void shouldRetrievePersistedOverallEvaluation() {
        // Arrange
        createRule("High value", RuleType.SOFT, 70, new Condition("amount", "GT", 25000));
        assertTrue(transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT).newlyCreated());
        TransactionEvaluation stored = transactionEvaluationRepository
                .findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID).orElseThrow();

        // Act
        TransactionEvaluationDto result = queryService.getTransactionEvaluation(TRANSACTION_ID);

        // Assert
        assertNotNull(result.getTransactionEvaluationId());
        assertEquals(stored.getId(), result.getTransactionEvaluationId());
        assertEquals(TRANSACTION_ID, result.getTransactionId());
        assertEquals(70L, result.getFraudScore());
        assertTrue(result.isFlagged());
        assertEquals(DecisionReason.SCORE_THRESHOLD_EXCEEDED, result.getDecisionReason());
        assertNotNull(result.getEvaluatedAt());
        assertEquals(stored.getEvaluatedAt(), result.getEvaluatedAt());
    }

    @Test
    void shouldRetrieveMatchedAndUnmatchedPersistedRuleResults() {
        // Arrange
        Rule soft = createRule("High value", RuleType.SOFT, 70, new Condition("amount", "GT", 25000));
        Rule unmatched = createRule("Very high value", RuleType.SOFT, 20, new Condition("amount", "GT", 50000));
        Rule hard = createRule("Hard limit", RuleType.HARD, null, new Condition("amount", "GT", 20000));
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);
        Long evaluationId = queryService.getTransactionEvaluation(TRANSACTION_ID).getTransactionEvaluationId();

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert: repository ordering is not guaranteed.
        assertEquals(3, results.size());
        EvaluationRuleResultDto softResult = results.stream().filter(r -> soft.getId().equals(r.getRuleId())).findFirst().orElseThrow();
        EvaluationRuleResultDto unmatchedResult = results.stream().filter(r -> unmatched.getId().equals(r.getRuleId())).findFirst().orElseThrow();
        EvaluationRuleResultDto hardResult = results.stream().filter(r -> hard.getId().equals(r.getRuleId())).findFirst().orElseThrow();
        assertEquals(evaluationId, softResult.getTransactionEvaluationId());
        assertEquals(evaluationId, unmatchedResult.getTransactionEvaluationId());
        assertEquals(evaluationId, hardResult.getTransactionEvaluationId());
        assertTrue(softResult.isMatched());
        assertEquals(70, softResult.getWeightApplied());
        assertEquals("High value", softResult.getRuleName());
        assertEquals(1, softResult.getRuleVersionNumber());
        assertEquals(RuleType.SOFT, softResult.getRuleSnapshot().getRuleType());
        assertFalse(unmatchedResult.isMatched());
        assertEquals(0, unmatchedResult.getWeightApplied());
        assertTrue(hardResult.isMatched());
        assertNull(hardResult.getWeightApplied());
        assertEquals(RuleType.HARD, hardResult.getRuleSnapshot().getRuleType());
    }

    @Test
    void shouldPreserveHistoricalSnapshotAfterCurrentRuleChanges() {
        // Arrange
        ConditionGroup originalConditions = new ConditionGroup("AND", List.of(
                new Condition("amount", "GT", 25000),
                new ConditionGroup("OR", List.of(new Condition("currency", "EQ", "ZAR"),
                        new Condition("currency", "EQ", "USD")))));
        Rule rule = createRule("Original rule", RuleType.SOFT, 70, originalConditions);
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);
        // Amend the persisted live rule, independently of the historical result.
        Rule current = ruleRepository.findById(rule.getId()).orElseThrow();
        current.setName("Amended rule");
        current.setWeight(10);
        current.setVersionNumber(2);
        current.setActive(false);
        current.setConditions(new Condition("amount", "GT", 50000));
        current.setUpdatedAt(OffsetDateTime.now());
        ruleRepository.saveAndFlush(current);

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);
        TransactionEvaluationDto evaluation = queryService.getTransactionEvaluation(TRANSACTION_ID);

        // Assert
        assertEquals(1, results.size());
        EvaluationRuleResultDto result = results.get(0);
        assertEquals(rule.getId(), result.getRuleId());
        assertEquals("Original rule", result.getRuleName());
        assertEquals(1, result.getRuleVersionNumber());
        assertTrue(result.isMatched());
        assertEquals(70, result.getWeightApplied());
        assertEquals(new RuleSnapshot(rule.getId(), "Original rule", RuleType.SOFT, 70, true, originalConditions), result.getRuleSnapshot());
        assertEquals(70L, evaluation.getFraudScore());
        assertTrue(evaluation.isFlagged());
        Rule reloaded = ruleRepository.findById(rule.getId()).orElseThrow();
        assertEquals("Amended rule", reloaded.getName());
        assertEquals(2, reloaded.getVersionNumber());
        assertEquals(10, reloaded.getWeight());
        assertFalse(reloaded.isActive());
        assertEquals(new Condition("amount", "GT", 50000), reloaded.getConditions());
    }

    @Test
    void shouldReturnOnlyResultsBelongingToRequestedTransaction() {
        // Arrange
        createRule("High value", RuleType.SOFT, 70, new Condition("amount", "GT", 25000));
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);
        transactionService.createTransaction(createRequest(SECOND_ID, "15000"), RECEIVED_AT);

        // Act
        TransactionEvaluationDto first = queryService.getTransactionEvaluation(TRANSACTION_ID);
        TransactionEvaluationDto second = queryService.getTransactionEvaluation(SECOND_ID);
        List<EvaluationRuleResultDto> firstResults = queryService.getEvaluationRuleResults(TRANSACTION_ID);
        List<EvaluationRuleResultDto> secondResults = queryService.getEvaluationRuleResults(SECOND_ID);

        // Assert
        assertNotEquals(first.getTransactionEvaluationId(), second.getTransactionEvaluationId());
        assertEquals(70L, first.getFraudScore());
        assertEquals(0L, second.getFraudScore());
        assertEquals(1, firstResults.size());
        assertEquals(1, secondResults.size());
        assertEquals(first.getTransactionEvaluationId(), firstResults.get(0).getTransactionEvaluationId());
        assertEquals(second.getTransactionEvaluationId(), secondResults.get(0).getTransactionEvaluationId());
        assertTrue(firstResults.get(0).isMatched());
        assertFalse(secondResults.get(0).isMatched());
    }

    @Test
    void shouldReturnEmptyRuleResultsWhenNoRulesWereEvaluated() {
        // Arrange
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);

        // Act
        TransactionEvaluationDto evaluation = queryService.getTransactionEvaluation(TRANSACTION_ID);
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert
        assertEquals(0L, evaluation.getFraudScore());
        assertFalse(evaluation.isFlagged());
        assertEquals(DecisionReason.BELOW_THRESHOLD, evaluation.getDecisionReason());
        assertTrue(results.isEmpty());
    }

    @Test
    void shouldRejectRequestsForMissingEvaluation() {
        // Arrange
        assertTrue(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(MISSING_ID).isEmpty());

        // Act and Assert
        assertThrows(TransactionEvaluationNotFoundException.class, () -> queryService.getTransactionEvaluation(MISSING_ID));
        assertThrows(TransactionEvaluationNotFoundException.class, () -> queryService.getEvaluationRuleResults(MISSING_ID));
    }

    @Test
    void shouldNotWriteToDatabaseWhenRetrievingEvaluationAndRuleResults() {
        // Arrange
        Rule rule = createRule("High value", RuleType.SOFT, 70, new Condition("amount", "GT", 25000));
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);
        long transactions = transactionRepository.count();
        long evaluations = transactionEvaluationRepository.count();
        long results = evaluationRuleResultRepository.count();
        Long lockVersion = ruleRepository.findById(rule.getId()).orElseThrow().getLockVersion();
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        boolean previouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            // Act
            queryService.getTransactionEvaluation(TRANSACTION_ID);
            queryService.getEvaluationRuleResults(TRANSACTION_ID);

            // Assert
            assertEquals(0L, statistics.getEntityInsertCount());
            assertEquals(0L, statistics.getEntityUpdateCount());
            assertEquals(0L, statistics.getEntityDeleteCount());
            assertEquals(transactions, transactionRepository.count());
            assertEquals(evaluations, transactionEvaluationRepository.count());
            assertEquals(results, evaluationRuleResultRepository.count());
            assertEquals(lockVersion, ruleRepository.findById(rule.getId()).orElseThrow().getLockVersion());
        } finally {
            statistics.setStatisticsEnabled(previouslyEnabled);
        }
    }

    @Test
    void shouldRejectSecondEvaluationForSameTransactionAtDatabaseLevel() {
        // Arrange
        transactionService.createTransaction(createRequest(TRANSACTION_ID, "30000"), RECEIVED_AT);
        Long originalId = queryService.getTransactionEvaluation(TRANSACTION_ID).getTransactionEvaluationId();
        long count = transactionEvaluationRepository.count();

        // Act: bypass service duplicate checks to exercise PostgreSQL's constraint.
        DataIntegrityViolationException exception = assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("""
                        INSERT INTO transaction_evaluations
                            (transaction_id, fraud_score, flagged, decision_reason, evaluated_at)
                        SELECT transaction_id, fraud_score, flagged, decision_reason, evaluated_at
                        FROM transaction_evaluations WHERE id = ?
                        """, originalId));

        // Assert: 23505 is PostgreSQL's unique-violation SQL state.
        SQLException cause = assertInstanceOf(SQLException.class, exception.getMostSpecificCause());
        assertEquals("23505", cause.getSQLState());
        assertEquals(count, transactionEvaluationRepository.count());
        assertEquals(originalId, queryService.getTransactionEvaluation(TRANSACTION_ID).getTransactionEvaluationId());
    }

    private Rule createRule(String name, RuleType type, Integer weight, RuleNode conditions) {
        Rule rule = new Rule(name, type, weight, true, conditions);
        OffsetDateTime now = OffsetDateTime.now();
        rule.setCreatedAt(now);
        rule.setUpdatedAt(now);
        rule.setCreatedBy("integration-test");
        rule.setUpdatedBy("integration-test");
        Rule saved = ruleRepository.saveAndFlush(rule);
        createdRuleIds.add(saved.getId());
        return saved;
    }

    private TransactionRequestDto createRequest(String transactionId, String amount) {
        TransactionRequestDto request = new TransactionRequestDto();
        request.setTransactionId(transactionId);
        request.setCustomerId("CUSTOMER-QUERY-001");
        request.setAmount(new BigDecimal(amount));
        request.setCurrency(Currency.ZAR);
        request.setTransactionType(TransactionType.TRANSFER);
        request.setTimestamp(Instant.parse("2026-11-25T10:00:00Z"));
        return request;
    }
}
