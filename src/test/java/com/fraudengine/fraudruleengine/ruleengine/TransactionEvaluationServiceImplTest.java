package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.enums.Country;
import com.fraudengine.fraudruleengine.enums.DecisionReason;
import com.fraudengine.fraudruleengine.enums.EvaluationStatus;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.repository.EvaluationRuleResultRepository;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import com.fraudengine.fraudruleengine.repository.TransactionEvaluationRepository;
import com.fraudengine.fraudruleengine.service.impl.TransactionEvaluationServiceImpl;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;


public class TransactionEvaluationServiceImplTest {

    private static final boolean MATCHED = true;
    private static final boolean NOT_MATCHED = false;

    private static final String TRANSACTION_ID = "TXN-001";

    private TransactionEvaluationRepository transactionEvaluationRepository;
    private RuleRepository ruleRepository;
    private EvaluationRuleResultRepository evaluationRuleResultRepository;
    private TransactionEvaluationServiceImpl transactionEvaluationService;
    private Transaction transaction;
    private FraudMetrics fraudMetrics;
    private FraudConfigurationService fraudConfigurationService;

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
        fraudMetrics = mock(FraudMetrics.class);
        fraudConfigurationService = mock(FraudConfigurationService.class);
        when(fraudConfigurationService.getCurrentThreshold()).thenReturn(70L);

        transactionEvaluationRepository = mock(TransactionEvaluationRepository.class);
        ruleRepository = mock(RuleRepository.class);
        evaluationRuleResultRepository = mock(EvaluationRuleResultRepository.class);

        // real evaluator and mapper, synchronous executor for deterministic business logic tests
        Executor synchronousExecutor = Runnable::run;

        transactionEvaluationService = new TransactionEvaluationServiceImpl(
                transactionEvaluationRepository,
                ruleRepository,
                new RuleEvaluator(),
                evaluationRuleResultRepository,
                new ObjectMapper(),
                synchronousExecutor,
                fraudMetrics,
                fraudConfigurationService
        );

        when(transactionEvaluationRepository.save(any(TransactionEvaluation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // every test evaluates a transaction of 30000
        transaction = new Transaction();
        transaction.setTransactionId(TRANSACTION_ID);
        transaction.setAmount(new BigDecimal("30000"));
    }


    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void shouldRecordUnflaggedEvaluationMetricsOnlyAfterCommit() {
        // Arrange
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of());

        // Act
        transactionEvaluationService.evaluateTransaction(transaction);

        // Assert before simulated commit
        verifyNoInteractions(fraudMetrics);
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, synchronizations.size());

        // Simulate successful commit
        synchronizations.get(0).afterCommit();

        ArgumentCaptor<Long> duration = ArgumentCaptor.forClass(Long.class);
        verify(fraudMetrics).recordSuccessfulEvaluation(eq(false), duration.capture());
        assertTrue(duration.getValue() >= 0);
        verifyNoMoreInteractions(fraudMetrics);
    }

    @Test
    void shouldRecordFlaggedEvaluationMetricsAfterCommit() {
        // Arrange
        Rule hardRule = rule(501L, "High Value", RuleType.HARD, null, 1, amountAbove(25000));
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(hardRule));

        // Act
        transactionEvaluationService.evaluateTransaction(transaction);

        // Assert before simulated commit
        verifyNoInteractions(fraudMetrics);
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, synchronizations.size());

        // Simulate successful commit
        synchronizations.get(0).afterCommit();

        ArgumentCaptor<Long> duration = ArgumentCaptor.forClass(Long.class);
        verify(fraudMetrics).recordSuccessfulEvaluation(eq(true), duration.capture());
        assertTrue(duration.getValue() >= 0);
        verifyNoMoreInteractions(fraudMetrics);
    }

    @Test
    void shouldNotRecordSuccessfulEvaluationMetricsAfterRollback() {
        // Arrange
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of());

        // Act
        transactionEvaluationService.evaluateTransaction(transaction);
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, synchronizations.size());
        synchronizations.get(0).afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);

        // Assert
        verifyNoInteractions(fraudMetrics);
    }

    @Test
    void shouldNotPropagateMetricRecordingFailureAfterCommit() {
        // Arrange
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of());
        doThrow(new IllegalStateException("Simulated metric recording failure"))
                .when(fraudMetrics).recordSuccessfulEvaluation(eq(false), anyLong());

        // Act
        transactionEvaluationService.evaluateTransaction(transaction);
        List<TransactionSynchronization> synchronizations =
                TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, synchronizations.size());

        // Assert
        assertDoesNotThrow(() -> synchronizations.get(0).afterCommit());
        verify(fraudMetrics).recordSuccessfulEvaluation(eq(false), anyLong());
    }

    // ---------------------------------------------------------------------
    // No active rules
    // ---------------------------------------------------------------------

    @Test
    void shouldNotFlagTransactionWhenNoActiveRules() {

        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of());

        TransactionEvaluationDto transactionEvaluationDto = transactionEvaluationService.evaluateTransaction(transaction);

        TransactionEvaluation capturedEvaluation = captureSavedEvaluation();

        assertDecision(transactionEvaluationDto, capturedEvaluation, 0L, false, DecisionReason.BELOW_THRESHOLD);

        assertTrue(capturedEvaluation.getEvaluationRuleResultList().isEmpty());

        assertTrue(captureSavedRuleResults().isEmpty());
    }


    // ---------------------------------------------------------------------
    // Soft rule scoring (threshold is 70, inclusive)
    // ---------------------------------------------------------------------

    static Stream<Arguments> softRuleScenarios() {
        return Stream.of(
                Arguments.of("no soft rules match",
                        List.of(
                                soft(30, amountAbove(50000), NOT_MATCHED, 0),
                                soft(40, amountAbove(50000), NOT_MATCHED, 0)),
                        0L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("one matching soft rule",
                        List.of(
                                soft(30, amountAbove(25000), MATCHED, 30)),
                        30L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("multiple matching soft rules below threshold",
                        List.of(
                                soft(20, amountAbove(25000), MATCHED, 20),
                                soft(30, amountAbove(25000), MATCHED, 30)),
                        50L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("matching and non-matching soft rules",
                        List.of(
                                soft(30, amountAbove(25000), MATCHED, 30),
                                soft(45, amountAbove(50000), NOT_MATCHED, 0),
                                soft(25, amountAbove(25000), MATCHED, 25)),
                        55L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("score of 69 is just below threshold",
                        List.of(
                                soft(40, amountAbove(25000), MATCHED, 40),
                                soft(29, amountAbove(25000), MATCHED, 29)),
                        69L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("score of exactly 70 reaches threshold",
                        List.of(
                                soft(40, amountAbove(25000), MATCHED, 40),
                                soft(30, amountAbove(25000), MATCHED, 30)),
                        70L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED),

                Arguments.of("score of 71 is above threshold",
                        List.of(
                                soft(40, amountAbove(25000), MATCHED, 40),
                                soft(31, amountAbove(25000), MATCHED, 31)),
                        71L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("softRuleScenarios")
    void shouldDecideFromSoftRuleScore(String scenario, List<RuleCase> ruleCases, long expectedScore, boolean expectedFlagged, DecisionReason expectedReason) {

        assertScenario(ruleCases, expectedScore, expectedFlagged, expectedReason);
    }


    // ---------------------------------------------------------------------
    // Hard rule precedence
    // ---------------------------------------------------------------------

    static Stream<Arguments> hardRuleScenarios() {
        return Stream.of(
                Arguments.of("non-matching hard rule",
                        List.of(
                                hard(amountAbove(50000), NOT_MATCHED)),
                        0L, false, DecisionReason.BELOW_THRESHOLD),

                Arguments.of("matching hard rule with matching soft rules below threshold",
                        List.of(
                                hard(amountAbove(25000), MATCHED),
                                soft(20, amountAbove(25000), MATCHED, 20)),
                        20L, true, DecisionReason.HARD_RULE_MATCH),

                Arguments.of("matching hard rule with matching soft rules above threshold",
                        List.of(
                                soft(40, amountAbove(25000), MATCHED, 40),
                                soft(35, amountAbove(25000), MATCHED, 35),
                                hard(amountAbove(25000), MATCHED)),
                        75L, true, DecisionReason.HARD_RULE_MATCH),

                Arguments.of("non-matching hard rule with matching soft rules above threshold",
                        List.of(
                                hard(amountAbove(50000), NOT_MATCHED),
                                soft(40, amountAbove(25000), MATCHED, 40),
                                soft(35, amountAbove(25000), MATCHED, 35)),
                        75L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED)
        );
    }

    @Test
    void shouldFlagTransactionWhenFraudScoreExceedsIntegerMaxValue() {

        // Arrange
        Rule ruleOne = rule(
                601L,
                "High Weight Rule One",
                RuleType.SOFT,
                2_000_000_000,
                1,
                amountAbove(25000)
        );

        Rule ruleTwo = rule(
                602L,
                "High Weight Rule Two",
                RuleType.SOFT,
                500_000_000,
                1,
                amountAbove(25000)
        );

        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of(ruleOne, ruleTwo));

        // Act
        TransactionEvaluationDto result =
                transactionEvaluationService.evaluateTransaction(transaction);

        TransactionEvaluation capturedEvaluation =
                captureSavedEvaluation();

        // Assert
        assertAll(
                () -> assertEquals(
                        2_500_000_000L,
                        result.getFraudScore().longValue()
                ),
                () -> assertTrue(result.isFlagged()),
                () -> assertEquals(
                        DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                        result.getDecisionReason()
                ),
                () -> assertEquals(
                        2_500_000_000L,
                        capturedEvaluation.getFraudScore().longValue()
                ),
                () -> assertTrue(capturedEvaluation.isFlagged())
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hardRuleScenarios")
    void shouldApplyHardRulePrecedence(String scenario, List<RuleCase> ruleCases, long expectedScore, boolean expectedFlagged, DecisionReason expectedReason) {

        assertScenario(ruleCases, expectedScore, expectedFlagged, expectedReason);
    }


    // ---------------------------------------------------------------------
    // Versioned rule snapshots
    // ---------------------------------------------------------------------

    @Test
    void shouldRecordVersionedSnapshotForEveryEvaluatedRule() {

        transaction.setCountry(Country.ZA);

        // hard rule at version 3: amount > 25000 AND (country = ZA OR country = NG)
        Condition amountCondition = new Condition("amount", "GT", 25000);
        Condition southAfricaCondition = new Condition("country", "EQ", "ZA");
        Condition nigeriaCondition = new Condition("country", "EQ", "NG");
        ConditionGroup countryGroup = new ConditionGroup("OR", new ArrayList<>(List.of(southAfricaCondition, nigeriaCondition)));
        ConditionGroup hardConditions = new ConditionGroup("AND", new ArrayList<>(List.of(amountCondition, countryGroup)));

        Rule hardRule = rule(301L, "High Value From Watched Country", RuleType.HARD, null, 3, hardConditions);

        // soft rule at version 1
        Condition softConditions = new Condition("amount", "GT", 50000);
        Rule softRule = rule(302L, "Very High Value", RuleType.SOFT, 25, 1, softConditions);

        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(hardRule, softRule));

        transactionEvaluationService.evaluateTransaction(transaction);

        TransactionEvaluation capturedEvaluation = captureSavedEvaluation();
        List<EvaluationRuleResult> capturedRuleResults = capturedEvaluation.getEvaluationRuleResultList();

        assertEquals(2, capturedRuleResults.size());

        EvaluationRuleResult hardResult = capturedRuleResults.get(0);
        assertSame(hardRule, hardResult.getRule());
        assertEquals(3, hardResult.getRuleVersionNumber());
        assertTrue(hardResult.isMatched());
        assertNull(hardResult.getWeightApplied());

        RuleSnapshot hardSnapshot = hardResult.getRuleSnapshot();
        assertEquals(301L, hardSnapshot.getId());
        assertEquals("High Value From Watched Country", hardSnapshot.getName());
        assertEquals(RuleType.HARD, hardSnapshot.getRuleType());
        assertNull(hardSnapshot.getWeight());
        assertTrue(hardSnapshot.isActive());

        EvaluationRuleResult softResult = capturedRuleResults.get(1);
        assertSame(softRule, softResult.getRule());
        assertEquals(1, softResult.getRuleVersionNumber());
        assertFalse(softResult.isMatched());
        assertEquals(0, softResult.getWeightApplied());

        RuleSnapshot softSnapshot = softResult.getRuleSnapshot();
        assertEquals(302L, softSnapshot.getId());
        assertEquals("Very High Value", softSnapshot.getName());
        assertEquals(RuleType.SOFT, softSnapshot.getRuleType());
        assertEquals(25, softSnapshot.getWeight());
        assertTrue(softSnapshot.isActive());

        // the snapshot holds an independent deep copy of the nested conditions
        ConditionGroup snapshotRoot = assertInstanceOf(ConditionGroup.class, hardSnapshot.getConditions());
        assertNotSame(hardConditions, snapshotRoot);
        assertEquals("AND", snapshotRoot.getOperator());
        assertEquals(2, snapshotRoot.getChildren().size());

        Condition snapshotAmount = assertInstanceOf(Condition.class, snapshotRoot.getChildren().get(0));
        assertNotSame(amountCondition, snapshotAmount);
        assertEquals("amount", snapshotAmount.getField());
        assertEquals("GT", snapshotAmount.getOperator());
        assertEquals(25000, snapshotAmount.getValue());

        ConditionGroup snapshotCountryGroup = assertInstanceOf(ConditionGroup.class, snapshotRoot.getChildren().get(1));
        assertNotSame(countryGroup, snapshotCountryGroup);
        assertEquals("OR", snapshotCountryGroup.getOperator());
        assertEquals(2, snapshotCountryGroup.getChildren().size());

        Condition snapshotSouthAfrica = assertInstanceOf(Condition.class, snapshotCountryGroup.getChildren().get(0));
        assertEquals("country", snapshotSouthAfrica.getField());
        assertEquals("EQ", snapshotSouthAfrica.getOperator());
        assertEquals("ZA", snapshotSouthAfrica.getValue());

        Condition snapshotNigeria = assertInstanceOf(Condition.class, snapshotCountryGroup.getChildren().get(1));
        assertEquals("country", snapshotNigeria.getField());
        assertEquals("EQ", snapshotNigeria.getOperator());
        assertEquals("NG", snapshotNigeria.getValue());

        // editing the live rule after evaluation must not rewrite the recorded snapshot
        hardConditions.setOperator("OR");
        amountCondition.setValue(99999);
        southAfricaCondition.setValue("US");

        assertEquals("AND", snapshotRoot.getOperator());
        assertEquals(25000, snapshotAmount.getValue());
        assertEquals("ZA", snapshotSouthAfrica.getValue());

        // the same results that are attached to the evaluation are persisted
        assertEquals(capturedRuleResults, captureSavedRuleResults());
    }


    // ---------------------------------------------------------------------
    // Active rule retrieval and repository interactions
    // ---------------------------------------------------------------------

    @Test
    void shouldEvaluateEveryRuleReturnedByActiveRuleQuery() {

        Rule ruleOne = rule(401L, "High Value Transaction", RuleType.HARD, null, 1, amountAbove(50000));
        Rule ruleTwo = rule(402L, "Medium Value Transaction", RuleType.SOFT, 20, 2, amountAbove(25000));
        Rule ruleThree = rule(403L, "Large Value Transaction", RuleType.SOFT, 30, 1, amountAbove(40000));

        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(ruleOne, ruleTwo, ruleThree));

        transactionEvaluationService.evaluateTransaction(transaction);

        // the service asks only for active rules, persists the evaluation, then persists the rule results
        InOrder inOrder = inOrder(ruleRepository, transactionEvaluationRepository, evaluationRuleResultRepository);
        inOrder.verify(ruleRepository).findRulesByActive(true);
        inOrder.verify(transactionEvaluationRepository).save(any(TransactionEvaluation.class));
        inOrder.verify(evaluationRuleResultRepository).saveAll(anyList());

        verifyNoMoreInteractions(ruleRepository, transactionEvaluationRepository, evaluationRuleResultRepository);

        // every returned rule is evaluated exactly once, in the order returned
        List<EvaluationRuleResult> savedRuleResults = captureSavedRuleResults();
        assertEquals(3, savedRuleResults.size());
        assertSame(ruleOne, savedRuleResults.get(0).getRule());
        assertSame(ruleTwo, savedRuleResults.get(1).getRule());
        assertSame(ruleThree, savedRuleResults.get(2).getRule());
    }


    // ---------------------------------------------------------------------
    // Existing tests
    // ---------------------------------------------------------------------

    @Test
    void shouldEvaluateTransaction() {

        TransactionEvaluationRepository transactionEvaluationRepository = mock(TransactionEvaluationRepository.class);

        RuleRepository ruleRepository = mock(RuleRepository.class);

        RuleEvaluator ruleEvaluator = new RuleEvaluator();

        EvaluationRuleResultRepository evaluationRuleResultRepository = mock(EvaluationRuleResultRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        Executor testExecutor = Runnable::run;

        TransactionEvaluationServiceImpl transactionEvaluationServiceImpl = new TransactionEvaluationServiceImpl(transactionEvaluationRepository, ruleRepository, ruleEvaluator, evaluationRuleResultRepository, objectMapper, testExecutor, fraudMetrics, fraudConfigurationService);

        Transaction transaction = new Transaction();
        transaction.setAmount(new BigDecimal("30000"));

        Condition condition = new Condition("amount", "GT", 25000);

        Rule rule = new Rule();

        rule.setName("High Value Transaction");
        rule.setRuleType(RuleType.HARD);
        rule.setActive(true);
        rule.setConditions(condition);

        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(rule));

        when(transactionEvaluationRepository.save(any(TransactionEvaluation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TransactionEvaluationDto transactionEvaluationDto = transactionEvaluationServiceImpl.evaluateTransaction(transaction);

        assertEquals(DecisionReason.HARD_RULE_MATCH, transactionEvaluationDto.getDecisionReason());

        assertTrue(transactionEvaluationDto.isFlagged());

        assertEquals(0L, transactionEvaluationDto.getFraudScore());

        verify(evaluationRuleResultRepository).saveAll(anyList());

        ArgumentCaptor<TransactionEvaluation> evaluationCaptor = ArgumentCaptor.forClass(TransactionEvaluation.class);

        verify(transactionEvaluationRepository).save(evaluationCaptor.capture());

        TransactionEvaluation capturedEvaluation = evaluationCaptor.getValue();

        assertEquals(0L, capturedEvaluation.getFraudScore());

        List<EvaluationRuleResult> capturedRuleResults = capturedEvaluation.getEvaluationRuleResultList();

        assertEquals(1, capturedRuleResults.size());

        EvaluationRuleResult capturedRuleResult = capturedRuleResults.get(0);

        assertTrue(capturedRuleResult.isMatched());

        assertNull(capturedRuleResult.getWeightApplied());

        assertNotNull(capturedRuleResult.getRuleSnapshot());

        RuleSnapshot capturedSnapshot = capturedRuleResult.getRuleSnapshot();

        assertEquals("High Value Transaction", capturedSnapshot.getName());

        assertNotSame(condition, capturedSnapshot.getConditions());

        Condition capturedCondition = (Condition) capturedSnapshot.getConditions();

        assertEquals("amount", capturedCondition.getField());
        assertEquals("GT", capturedCondition.getOperator());
        assertEquals(25000, capturedCondition.getValue());
    }

    @Test
    void shouldPropagateRuleEvaluationFailure() {

        TransactionEvaluationRepository transactionEvaluationRepository = mock(TransactionEvaluationRepository.class);

        RuleRepository ruleRepository = mock(RuleRepository.class);

        RuleEvaluator ruleEvaluator = mock(RuleEvaluator.class);

        EvaluationRuleResultRepository evaluationRuleResultRepository = mock(EvaluationRuleResultRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        Executor testExecutor = Runnable::run;

        TransactionEvaluationServiceImpl transactionEvaluationService = new TransactionEvaluationServiceImpl(transactionEvaluationRepository, ruleRepository, ruleEvaluator, evaluationRuleResultRepository, objectMapper, testExecutor, fraudMetrics, fraudConfigurationService);

        Transaction transaction = new Transaction();
        transaction.setAmount(new BigDecimal("30000"));

        Condition condition = new Condition("amount", "GT", 25000);

        Rule rule = new Rule();
        rule.setName("High Value Transaction");
        rule.setRuleType(RuleType.HARD);
        rule.setActive(true);
        rule.setConditions(condition);

        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(rule));

        when(ruleEvaluator.evaluate(any(), any())).thenThrow(new IllegalStateException("Simulated rule failure"));

        RuleEvaluationException exception = assertThrows(RuleEvaluationException.class, () -> transactionEvaluationService.evaluateTransaction(transaction));

        assertEquals("Failed to evaluate rule: High Value Transaction", exception.getMessage());

        assertNotNull(exception.getCause());

        assertEquals("Simulated rule failure", exception.getCause().getMessage());

        verify(transactionEvaluationRepository, never()).save(any(TransactionEvaluation.class));

        verify(evaluationRuleResultRepository, never()).saveAll(anyList());

        // a failed evaluation must not mark the transaction as completed
        assertEquals(EvaluationStatus.PENDING, transaction.getEvaluationStatus());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
        verifyNoInteractions(fraudMetrics);
    }


    static Stream<Arguments> configurableThresholdScenarios() {
        return Stream.of(
                Arguments.of(80, 70L, false, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED),
                Arguments.of(80, 100L, false, false, DecisionReason.BELOW_THRESHOLD),
                Arguments.of(100, 100L, false, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED),
                Arguments.of(99, 100L, false, false, DecisionReason.BELOW_THRESHOLD),
                Arguments.of(0, 100L, true, true, DecisionReason.HARD_RULE_MATCH),
                Arguments.of(100, Long.MAX_VALUE, false, false, DecisionReason.BELOW_THRESHOLD)
        );
    }

    @ParameterizedTest
    @MethodSource("configurableThresholdScenarios")
    void shouldApplyConfiguredThreshold(int score, long threshold, boolean hardMatched,
                                        boolean flagged, DecisionReason reason) {
        when(fraudConfigurationService.getCurrentThreshold()).thenReturn(threshold);
        List<Rule> rules = new ArrayList<>();
        if (score > 0) {
            rules.add(rule(701L, "Soft rule", RuleType.SOFT, score, 1, amountAbove(25000)));
        }
        if (hardMatched) {
            rules.add(rule(702L, "Hard rule", RuleType.HARD, null, 1, amountAbove(25000)));
        }
        when(ruleRepository.findRulesByActive(true)).thenReturn(rules);

        TransactionEvaluationDto result = transactionEvaluationService.evaluateTransaction(transaction);
        TransactionEvaluation saved = captureSavedEvaluation();

        assertDecision(result, saved, score, flagged, reason);
        assertEquals(threshold, result.getFraudThresholdApplied().longValue());
        assertEquals(threshold, saved.getFraudThresholdApplied().longValue());
        InOrder order = inOrder(fraudConfigurationService, ruleRepository);
        order.verify(fraudConfigurationService).getCurrentThreshold();
        order.verify(ruleRepository).findRulesByActive(true);
        verifyNoMoreInteractions(fraudConfigurationService);
    }

    @Test
    void shouldCaptureThresholdOnceAcrossMultipleRules() {
        when(fraudConfigurationService.getCurrentThreshold()).thenReturn(70L, 100L);
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(
                rule(703L, "First", RuleType.SOFT, 40, 1, amountAbove(25000)),
                rule(704L, "Second", RuleType.SOFT, 40, 1, amountAbove(25000))));
        TransactionEvaluationDto result = transactionEvaluationService.evaluateTransaction(transaction);
        TransactionEvaluation saved = captureSavedEvaluation();
        assertDecision(result, saved, 80L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED);
        assertEquals(70L, saved.getFraudThresholdApplied().longValue());
        assertEquals(70L, result.getFraudThresholdApplied().longValue());
        verify(fraudConfigurationService, times(1)).getCurrentThreshold();
    }

    @Test
    void shouldNotEvaluateWhenThresholdRetrievalFails() {
        IllegalStateException failure = new IllegalStateException("Configuration unavailable");
        when(fraudConfigurationService.getCurrentThreshold()).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> transactionEvaluationService.evaluateTransaction(transaction)));
        verifyNoInteractions(ruleRepository, evaluationRuleResultRepository, fraudMetrics);
        verify(transactionEvaluationRepository, never()).save(any(TransactionEvaluation.class));
        assertEquals(EvaluationStatus.PENDING, transaction.getEvaluationStatus());
        assertTrue(TransactionSynchronizationManager.getSynchronizations().isEmpty());
    }

    // ---------------------------------------------------------------------
    // Test helpers
    // ---------------------------------------------------------------------

    /**
     * One rule in a scenario, with its expected outcome stated explicitly
     * rather than derived from the rule's weight or type.
     */
    record RuleCase(RuleType ruleType, Integer weight, RuleNode conditions, boolean expectedMatched, Integer expectedWeightApplied) {

        @Override
        public String toString() {
            return ruleType + (weight == null ? "" : "(" + weight + ")") + (expectedMatched ? " matched" : " not matched");
        }
    }

    private static RuleCase soft(int weight, RuleNode conditions, boolean expectedMatched, int expectedWeightApplied) {
        return new RuleCase(RuleType.SOFT, weight, conditions, expectedMatched, expectedWeightApplied);
    }

    private static RuleCase hard(RuleNode conditions, boolean expectedMatched) {
        return new RuleCase(RuleType.HARD, null, conditions, expectedMatched, null);
    }

    // the evaluated transaction amount is 30000
    private static Condition amountAbove(int threshold) {
        return new Condition("amount", "GT", threshold);
    }

    private static Rule rule(Long id, String name, RuleType ruleType, Integer weight, int versionNumber, RuleNode conditions) {
        Rule rule = new Rule(name, ruleType, weight, true, conditions);
        rule.setVersionNumber(versionNumber);

        // id is database generated and has no setter
        ReflectionTestUtils.setField(rule, "id", id);

        return rule;
    }

    private void assertScenario(List<RuleCase> ruleCases, long expectedScore, boolean expectedFlagged, DecisionReason expectedReason) {

        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < ruleCases.size(); i++) {
            RuleCase ruleCase = ruleCases.get(i);
            rules.add(rule(100L + i, "Rule " + (i + 1), ruleCase.ruleType(), ruleCase.weight(), i + 1, ruleCase.conditions()));
        }

        when(ruleRepository.findRulesByActive(true)).thenReturn(rules);

        TransactionEvaluationDto transactionEvaluationDto = transactionEvaluationService.evaluateTransaction(transaction);

        TransactionEvaluation capturedEvaluation = captureSavedEvaluation();

        assertDecision(transactionEvaluationDto, capturedEvaluation, expectedScore, expectedFlagged, expectedReason);

        List<EvaluationRuleResult> capturedRuleResults = capturedEvaluation.getEvaluationRuleResultList();
        assertEquals(ruleCases.size(), capturedRuleResults.size(), "one result per evaluated rule");

        for (int i = 0; i < ruleCases.size(); i++) {
            assertRuleResult(capturedRuleResults.get(i), capturedEvaluation, rules.get(i), ruleCases.get(i));
        }

        assertEquals(capturedRuleResults, captureSavedRuleResults());
    }

    private void assertDecision(TransactionEvaluationDto transactionEvaluationDto, TransactionEvaluation capturedEvaluation, long expectedScore, boolean expectedFlagged, DecisionReason expectedReason) {

        // returned DTO
        assertEquals(TRANSACTION_ID, transactionEvaluationDto.getTransactionId());
        assertEquals(expectedScore, transactionEvaluationDto.getFraudScore());
        assertEquals(expectedFlagged, transactionEvaluationDto.isFlagged());
        assertEquals(expectedReason, transactionEvaluationDto.getDecisionReason());

        // persisted entity
        assertSame(transaction, capturedEvaluation.getTransaction());
        assertEquals(expectedScore, capturedEvaluation.getFraudScore());
        assertEquals(expectedFlagged, capturedEvaluation.isFlagged());
        assertEquals(expectedReason, capturedEvaluation.getDecisionReason());
        assertNotNull(capturedEvaluation.getEvaluatedAt());
        assertFalse(capturedEvaluation.getEvaluatedAt().isAfter(LocalDateTime.now()));

        assertEquals(EvaluationStatus.COMPLETED, transaction.getEvaluationStatus());
    }

    private void assertRuleResult(EvaluationRuleResult result, TransactionEvaluation capturedEvaluation, Rule rule, RuleCase ruleCase) {

        String description = rule.getName() + " [" + ruleCase + "]";

        assertSame(capturedEvaluation, result.getTransactionEvaluation(), description);
        assertSame(rule, result.getRule(), description);
        assertEquals(ruleCase.expectedMatched(), result.isMatched(), description);
        assertEquals(ruleCase.expectedWeightApplied(), result.getWeightApplied(), description);
        assertEquals(rule.getVersionNumber(), result.getRuleVersionNumber(), description);

        RuleSnapshot snapshot = result.getRuleSnapshot();
        assertNotNull(snapshot, description);
        assertEquals(rule.getId(), snapshot.getId(), description);
        assertEquals(rule.getName(), snapshot.getName(), description);
        assertEquals(ruleCase.ruleType(), snapshot.getRuleType(), description);
        assertEquals(ruleCase.weight(), snapshot.getWeight(), description);
        assertTrue(snapshot.isActive(), description);

        Condition snapshotCondition = assertInstanceOf(Condition.class, snapshot.getConditions(), description);
        Condition ruleCondition = (Condition) rule.getConditions();
        assertNotSame(ruleCondition, snapshotCondition, description);
        assertEquals(ruleCondition.getField(), snapshotCondition.getField(), description);
        assertEquals(ruleCondition.getOperator(), snapshotCondition.getOperator(), description);
        assertEquals(ruleCondition.getValue(), snapshotCondition.getValue(), description);
    }

    private TransactionEvaluation captureSavedEvaluation() {
        ArgumentCaptor<TransactionEvaluation> evaluationCaptor = ArgumentCaptor.forClass(TransactionEvaluation.class);
        verify(transactionEvaluationRepository).save(evaluationCaptor.capture());
        return evaluationCaptor.getValue();
    }

    @SuppressWarnings("unchecked")
    private List<EvaluationRuleResult> captureSavedRuleResults() {
        ArgumentCaptor<List<EvaluationRuleResult>> resultsCaptor = ArgumentCaptor.forClass(List.class);
        verify(evaluationRuleResultRepository).saveAll(resultsCaptor.capture());
        return resultsCaptor.getValue();
    }
}
