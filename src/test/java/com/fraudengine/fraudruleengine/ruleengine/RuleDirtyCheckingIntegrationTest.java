package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.enums.Currency;
import com.fraudengine.fraudruleengine.enums.RuleChangeType;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.enums.TransactionType;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.RuleVersion;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.repository.*;
import com.fraudengine.fraudruleengine.service.TransactionService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class RuleDirtyCheckingIntegrationTest {

    private static final String TRANSACTION_ID = "TXN-DIRTY-CHECK-001";

    @Autowired private RuleRepository ruleRepository;
    @Autowired private RuleVersionRepository ruleVersionRepository;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionEvaluationRepository transactionEvaluationRepository;
    @Autowired private EvaluationRuleResultRepository evaluationRuleResultRepository;
    @Autowired private TransactionService transactionService;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;
    private Statistics statistics;
    private boolean statisticsPreviouslyEnabled;
    private Long createdRuleId;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statisticsPreviouslyEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
    }

    @AfterEach
    void cleanUp() {
        try {
            // Delete dependent rows before deleting the transaction and rule.
            transactionTemplate.executeWithoutResult(status -> {
                for (EvaluationRuleResult result : evaluationRuleResultRepository.findAll()) {
                    if (TRANSACTION_ID.equals(result.getTransactionEvaluation().getTransaction().getTransactionId())) {
                        evaluationRuleResultRepository.delete(result);
                    }
                }
                evaluationRuleResultRepository.flush();
                for (TransactionEvaluation evaluation : transactionEvaluationRepository.findAll()) {
                    if (TRANSACTION_ID.equals(evaluation.getTransaction().getTransactionId())) {
                        transactionEvaluationRepository.delete(evaluation);
                    }
                }
                transactionEvaluationRepository.flush();
                transactionRepository.findTransactionByTransactionId(TRANSACTION_ID)
                        .ifPresent(transactionRepository::delete);
                if (createdRuleId != null) {
                    ruleVersionRepository.deleteAll(
                            ruleVersionRepository.findByRule_IdOrderByVersionNumberDesc(createdRuleId));
                    ruleVersionRepository.flush();
                    ruleRepository.deleteById(createdRuleId);
                }
            });
        } finally {
            statistics.setStatisticsEnabled(statisticsPreviouslyEnabled);
        }
    }

    @Test
    void shouldNotUpdateUnchangedRuleInReadWriteTransaction() {
        // Arrange
        Rule rule = createTestRule();
        Long originalLockVersion = rule.getLockVersion();
        statistics.clear();

        // Act: load a managed entity and commit without changing it.
        transactionTemplate.executeWithoutResult(status -> {
            Rule loadedRule = ruleRepository.findById(rule.getId()).orElseThrow();
            assertEquals(rule.getConditions(), loadedRule.getConditions());
        });

        // Assert
        assertEquals(0L, statistics.getEntityStatistics(Rule.class.getName()).getUpdateCount());
        Rule reloadedRule = ruleRepository.findById(rule.getId()).orElseThrow();
        assertEquals(originalLockVersion, reloadedRule.getLockVersion());
    }

    @Test
    void shouldEvaluateNestedDecimalRuleWithoutUpdatingRuleOrSnapshot() {
        // Arrange
        Rule rule = createTestRule();
        Long originalLockVersion = rule.getLockVersion();
        TransactionRequestDto request = createTestTransaction();
        statistics.clear();

        // Act
        boolean newlyCreated = transactionService.createTransaction(request,
                Instant.parse("2026-11-25T10:00:01Z")).newlyCreated();

        // Assert: the service transaction has committed.
        assertTrue(newlyCreated);
        assertEquals(0L, statistics.getEntityStatistics(Rule.class.getName()).getUpdateCount());
        assertEquals(0L, statistics.getEntityStatistics(EvaluationRuleResult.class.getName()).getUpdateCount());
        assertEquals(1L, statistics.getEntityStatistics(EvaluationRuleResult.class.getName()).getInsertCount());
        Rule reloadedRule = ruleRepository.findById(rule.getId()).orElseThrow();
        assertEquals(originalLockVersion, reloadedRule.getLockVersion());
        assertEquals(rule.getConditions(), reloadedRule.getConditions());
        EvaluationRuleResult result = findTestResult();
        assertTrue(result.isMatched());
        assertEquals(70, result.getWeightApplied());
        assertEquals(70L, result.getTransactionEvaluation().getFraudScore());
        assertTrue(result.getTransactionEvaluation().isFlagged());
        assertEquals(rule.getConditions(), result.getRuleSnapshot().getConditions());
    }

    @Test
    void shouldPersistNestedConditionChangeAndIncrementLockVersionOnce() {
        // Arrange
        Rule rule = createTestRule();
        Long originalLockVersion = rule.getLockVersion();
        statistics.clear();

        // Act: change a nested leaf directly on a managed entity.
        transactionTemplate.executeWithoutResult(status -> {
            Rule managedRule = ruleRepository.findById(rule.getId()).orElseThrow();
            ConditionGroup outer = (ConditionGroup) managedRule.getConditions();
            ConditionGroup inner = (ConditionGroup) outer.getChildren().get(1);
            Condition currency = (Condition) inner.getChildren().get(0);
            currency.setValue("USD");
        });

        // Assert
        assertEquals(1L, statistics.getEntityStatistics(Rule.class.getName()).getUpdateCount());
        Rule reloadedRule = ruleRepository.findById(rule.getId()).orElseThrow();
        assertEquals(originalLockVersion + 1L, reloadedRule.getLockVersion().longValue());
        ConditionGroup outer = (ConditionGroup) reloadedRule.getConditions();
        ConditionGroup inner = (ConditionGroup) outer.getChildren().get(1);
        Condition currency = (Condition) inner.getChildren().get(0);
        assertEquals("USD", currency.getValue());
    }

    @Test
    void shouldRejectStaleRuleUpdate() {
        // Arrange: two independent, detached copies of the same database row.
        Rule rule = createTestRule();
        Rule firstCopy = ruleRepository.findById(rule.getId()).orElseThrow();
        Rule staleCopy = ruleRepository.findById(rule.getId()).orElseThrow();
        assertNotSame(firstCopy, staleCopy);
        assertEquals(firstCopy.getLockVersion(), staleCopy.getLockVersion());
        Long originalLockVersion = firstCopy.getLockVersion();
        firstCopy.setName("Winning update");
        staleCopy.setName("Stale update");

        // Act
        ruleRepository.saveAndFlush(firstCopy);

        // Assert: the stale copy cannot overwrite the committed update.
        assertThrows(OptimisticLockingFailureException.class,
                () -> ruleRepository.saveAndFlush(staleCopy));
        Rule reloadedRule = ruleRepository.findById(rule.getId()).orElseThrow();
        assertEquals("Winning update", reloadedRule.getName());
        assertEquals(originalLockVersion + 1L, reloadedRule.getLockVersion().longValue());
    }

    @Test
    void shouldNotUpdateUnchangedEvaluationRuleResult() {
        // Arrange
        createTestRule();
        transactionService.createTransaction(createTestTransaction(),
                Instant.parse("2026-11-25T10:00:01Z"));
        EvaluationRuleResult original = findTestResult();
        statistics.clear();

        // Act
        transactionTemplate.executeWithoutResult(status -> {
            EvaluationRuleResult loaded = evaluationRuleResultRepository.findById(original.getId()).orElseThrow();
            assertEquals(original.getRuleSnapshot(), loaded.getRuleSnapshot());
        });

        // Assert
        assertEquals(0L, statistics.getEntityStatistics(EvaluationRuleResult.class.getName()).getUpdateCount());
        assertEquals(0L, statistics.getEntityStatistics(Rule.class.getName()).getUpdateCount());
    }

    @Test
    void shouldNotUpdateUnchangedHistoricalRuleVersion() {
        // Arrange
        Rule rule = createTestRule();
        RuleVersion version = new RuleVersion(rule, rule.getVersionNumber(), rule.getName(),
                rule.getRuleType(), rule.getWeight(), rule.isActive(), createNestedConditions(),
                OffsetDateTime.now(), "integration-test", "integration-test",
                "Initial rule creation", RuleChangeType.CREATED);
        statistics.clear();
        RuleVersion savedVersion = ruleVersionRepository.saveAndFlush(version);
        assertEquals(1L, statistics.getEntityStatistics(RuleVersion.class.getName()).getInsertCount());
        assertEquals(0L, statistics.getEntityStatistics(RuleVersion.class.getName()).getUpdateCount());
        statistics.clear();

        // Act
        transactionTemplate.executeWithoutResult(status -> {
            RuleVersion loaded = ruleVersionRepository.findById(savedVersion.getId()).orElseThrow();
            assertEquals(savedVersion.getConditions(), loaded.getConditions());
        });

        // Assert
        assertEquals(0L, statistics.getEntityStatistics(RuleVersion.class.getName()).getUpdateCount());
        assertEquals(0L, statistics.getEntityStatistics(Rule.class.getName()).getUpdateCount());
    }

    private Rule createTestRule() {
        assertTrue(ruleRepository.findRulesByActive(true).isEmpty(),
                "This test requires an empty set of active rules");
        Rule rule = new Rule("Dirty checking test rule", RuleType.SOFT, 70, true, createNestedConditions());
        OffsetDateTime now = OffsetDateTime.now();
        rule.setCreatedAt(now);
        rule.setUpdatedAt(now);
        rule.setCreatedBy("integration-test");
        rule.setUpdatedBy("integration-test");
        Rule savedRule = ruleRepository.saveAndFlush(rule);
        createdRuleId = savedRule.getId();
        return ruleRepository.findById(createdRuleId).orElseThrow();
    }

    private ConditionGroup createNestedConditions() {
        Condition amount = new Condition("amount", "GT", 25000.75);
        Condition currency = new Condition("currency", "EQ", "ZAR");
        Condition transactionType = new Condition("transactionType", "EQ", "TRANSFER");
        ConditionGroup inner = new ConditionGroup("AND", List.of(currency, transactionType));
        return new ConditionGroup("AND", List.of(amount, inner));
    }

    private TransactionRequestDto createTestTransaction() {
        TransactionRequestDto request = new TransactionRequestDto();
        request.setTransactionId(TRANSACTION_ID);
        request.setCustomerId("CUSTOMER-001");
        request.setAmount(new BigDecimal("30000.00"));
        request.setCurrency(Currency.ZAR);
        request.setTransactionType(TransactionType.TRANSFER);
        request.setTimestamp(Instant.parse("2026-11-25T10:00:00Z"));
        return request;
    }

    private EvaluationRuleResult findTestResult() {
        // The fixture creates exactly one active rule and one evaluation result.
        List<EvaluationRuleResult> results = evaluationRuleResultRepository.findAll();
        assertEquals(1, results.size());
        EvaluationRuleResult result = results.get(0);
        assertEquals(TRANSACTION_ID, result.getTransactionEvaluation().getTransaction().getTransactionId());
        return result;
    }
}
