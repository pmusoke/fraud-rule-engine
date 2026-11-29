package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.enums.DecisionReason;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.TransactionEvaluationNotFoundException;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.repository.EvaluationRuleResultRepository;
import com.fraudengine.fraudruleengine.repository.TransactionEvaluationRepository;
import com.fraudengine.fraudruleengine.service.impl.TransactionEvaluationQueryServiceImpl;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class TransactionEvaluationQueryServiceImplTest {

    private static final String TRANSACTION_ID = "TXN-001";
    private static final Long EVALUATION_ID = 10L;
    private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 11, 15, 12, 30);

    private TransactionEvaluationRepository transactionEvaluationRepository;
    private EvaluationRuleResultRepository evaluationRuleResultRepository;
    private TransactionEvaluationQueryServiceImpl queryService;
    private TransactionEvaluation evaluation;

    @BeforeEach
    void setUp() {
        transactionEvaluationRepository = mock(TransactionEvaluationRepository.class);
        evaluationRuleResultRepository = mock(EvaluationRuleResultRepository.class);
        queryService = new TransactionEvaluationQueryServiceImpl(
                transactionEvaluationRepository, evaluationRuleResultRepository);

        Transaction transaction = new Transaction();
        transaction.setTransactionId(TRANSACTION_ID);

        // Simulate a persisted entity without changing its database-generated ID field.
        evaluation = spy(new TransactionEvaluation(transaction, 70L, true,
                DecisionReason.SCORE_THRESHOLD_EXCEEDED, EVALUATED_AT));
        evaluation.setFraudThresholdApplied(70L);
        doReturn(EVALUATION_ID).when(evaluation).getId();
    }

    @Test
    void shouldRetrieveOverallEvaluationByBusinessTransactionId() {
        // Arrange
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));

        // Act
        TransactionEvaluationDto result = queryService.getTransactionEvaluation(TRANSACTION_ID);

        // Assert
        assertEquals(EVALUATION_ID, result.getTransactionEvaluationId());
        assertEquals(TRANSACTION_ID, result.getTransactionId());
        assertEquals(70L, result.getFraudScore());
        assertEquals(70L, result.getFraudThresholdApplied().longValue());
        assertTrue(result.isFlagged());
        assertEquals(DecisionReason.SCORE_THRESHOLD_EXCEEDED, result.getDecisionReason());
        assertEquals(EVALUATED_AT, result.getEvaluatedAt());

        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository);
        verifyNoInteractions(evaluationRuleResultRepository);
    }

    @Test
    void shouldReturnStoredUnflaggedEvaluation() {
        // Arrange
        evaluation.setFraudScore(0L);
        evaluation.setFlagged(false);
        evaluation.setDecisionReason(DecisionReason.BELOW_THRESHOLD);
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));

        // Act
        TransactionEvaluationDto result = queryService.getTransactionEvaluation(TRANSACTION_ID);

        // Assert
        assertEquals(EVALUATION_ID, result.getTransactionEvaluationId());
        assertEquals(TRANSACTION_ID, result.getTransactionId());
        assertEquals(0L, result.getFraudScore());
        assertEquals(70L, result.getFraudThresholdApplied().longValue());
        assertFalse(result.isFlagged());
        assertEquals(DecisionReason.BELOW_THRESHOLD, result.getDecisionReason());
        assertEquals(EVALUATED_AT, result.getEvaluatedAt());
        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository);
        verifyNoInteractions(evaluationRuleResultRepository);
    }

    @Test
    void shouldReturnStoredNonDefaultThreshold() {
        evaluation.setFraudThresholdApplied(100L);
        evaluation.setFraudScore(80L);
        evaluation.setFlagged(false);
        evaluation.setDecisionReason(DecisionReason.BELOW_THRESHOLD);
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));

        TransactionEvaluationDto result = queryService.getTransactionEvaluation(TRANSACTION_ID);

        assertEquals(100L, result.getFraudThresholdApplied().longValue());
        assertEquals(80L, result.getFraudScore().longValue());
        assertFalse(result.isFlagged());
        assertEquals(DecisionReason.BELOW_THRESHOLD, result.getDecisionReason());
    }

    @Test
    void shouldPreserveNullThresholdForLegacyEvaluation() {
        evaluation.setFraudThresholdApplied(null);
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));

        TransactionEvaluationDto result = queryService.getTransactionEvaluation(TRANSACTION_ID);

        assertNull(result.getFraudThresholdApplied());
        assertTrue(result.isFlagged());
        assertEquals(DecisionReason.SCORE_THRESHOLD_EXCEEDED, result.getDecisionReason());
    }

    @Test
    void shouldThrowExceptionWhenOverallEvaluationDoesNotExist() {
        // Arrange
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId("TXN-MISSING"))
                .thenReturn(Optional.empty());

        // Act
        TransactionEvaluationNotFoundException exception = assertThrows(
                TransactionEvaluationNotFoundException.class,
                () -> queryService.getTransactionEvaluation("TXN-MISSING"));

        // Assert
        assertEquals("TransactionEvaluation could not be found with transactionId: TXN-MISSING", exception.getMessage());
        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId("TXN-MISSING");
        verifyNoMoreInteractions(transactionEvaluationRepository);
        verifyNoInteractions(evaluationRuleResultRepository);
    }

    @Test
    void shouldReturnMatchedAndUnmatchedSoftRuleResults() {
        // Arrange
        Condition matchedCondition = new Condition("amount", "GT", 25000);
        Rule matchedRule = spy(new Rule("High Value", RuleType.SOFT, 70, true, matchedCondition));
        doReturn(101L).when(matchedRule).getId();
        RuleSnapshot matchedSnapshot = new RuleSnapshot(101L, "High Value", RuleType.SOFT, 70, true, matchedCondition);
        EvaluationRuleResult matchedResult = new EvaluationRuleResult(evaluation, matchedRule, 1, true, 70, matchedSnapshot);

        Condition unmatchedCondition = new Condition("amount", "GT", 50000);
        Rule unmatchedRule = spy(new Rule("Very High Value", RuleType.SOFT, 40, true, unmatchedCondition));
        doReturn(102L).when(unmatchedRule).getId();
        RuleSnapshot unmatchedSnapshot = new RuleSnapshot(102L, "Very High Value", RuleType.SOFT, 40, true, unmatchedCondition);
        EvaluationRuleResult unmatchedResult = new EvaluationRuleResult(evaluation, unmatchedRule, 2, false, 0, unmatchedSnapshot);

        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));
        when(evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID))
                .thenReturn(List.of(matchedResult, unmatchedResult));

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert
        assertEquals(2, results.size());
        EvaluationRuleResultDto first = results.get(0);
        assertEquals(EVALUATION_ID, first.getTransactionEvaluationId());
        assertEquals(101L, first.getRuleId());
        assertEquals(1, first.getRuleVersionNumber());
        assertEquals("High Value", first.getRuleName());
        assertTrue(first.isMatched());
        assertEquals(70, first.getWeightApplied());
        assertEquals(matchedSnapshot, first.getRuleSnapshot());

        EvaluationRuleResultDto second = results.get(1);
        assertEquals(EVALUATION_ID, second.getTransactionEvaluationId());
        assertEquals(102L, second.getRuleId());
        assertEquals(2, second.getRuleVersionNumber());
        assertEquals("Very High Value", second.getRuleName());
        assertFalse(second.isMatched());
        assertEquals(0, second.getWeightApplied());
        assertEquals(unmatchedSnapshot, second.getRuleSnapshot());

        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verify(evaluationRuleResultRepository).findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository, evaluationRuleResultRepository);
    }

    @Test
    void shouldPreserveNullWeightsForMatchedAndUnmatchedHardRules() {
        // Arrange
        evaluation.setFraudScore(0L);
        evaluation.setDecisionReason(DecisionReason.HARD_RULE_MATCH);
        Condition firstCondition = new Condition("amount", "GT", 25000);
        Rule firstRule = spy(new Rule("Hard High Value", RuleType.HARD, null, true, firstCondition));
        doReturn(201L).when(firstRule).getId();
        RuleSnapshot firstSnapshot = new RuleSnapshot(201L, "Hard High Value", RuleType.HARD, null, true, firstCondition);
        EvaluationRuleResult firstResult = new EvaluationRuleResult(evaluation, firstRule, 1, true, null, firstSnapshot);

        Condition secondCondition = new Condition("amount", "GT", 50000);
        Rule secondRule = spy(new Rule("Hard Very High Value", RuleType.HARD, null, true, secondCondition));
        doReturn(202L).when(secondRule).getId();
        RuleSnapshot secondSnapshot = new RuleSnapshot(202L, "Hard Very High Value", RuleType.HARD, null, true, secondCondition);
        EvaluationRuleResult secondResult = new EvaluationRuleResult(evaluation, secondRule, 1, false, null, secondSnapshot);

        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));
        when(evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID))
                .thenReturn(List.of(firstResult, secondResult));

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert
        assertEquals(2, results.size());
        assertEquals(201L, results.get(0).getRuleId());
        assertTrue(results.get(0).isMatched());
        assertNull(results.get(0).getWeightApplied());
        assertEquals(firstSnapshot, results.get(0).getRuleSnapshot());
        assertEquals(202L, results.get(1).getRuleId());
        assertFalse(results.get(1).isMatched());
        assertNull(results.get(1).getWeightApplied());
        assertEquals(secondSnapshot, results.get(1).getRuleSnapshot());
        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verify(evaluationRuleResultRepository).findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository, evaluationRuleResultRepository);
    }

    @Test
    void shouldReturnHistoricalRuleDetailsInsteadOfCurrentRuleDetails() {
        // Arrange: the current rule has changed since version 1 was evaluated.
        Rule currentRule = spy(new Rule("Updated Rule", RuleType.HARD, null, false,
                new Condition("amount", "GT", 99999)));
        doReturn(301L).when(currentRule).getId();
        currentRule.setVersionNumber(2);

        ConditionGroup historicalConditions = new ConditionGroup("AND", List.of(
                new Condition("amount", "GT", 25000),
                new ConditionGroup("OR", List.of(
                        new Condition("country", "EQ", "UG"),
                        new Condition("currency", "EQ", "USD")))));
        RuleSnapshot historicalSnapshot = new RuleSnapshot(301L, "Original Rule", RuleType.SOFT, 70, true, historicalConditions);
        EvaluationRuleResult storedResult = new EvaluationRuleResult(evaluation, currentRule, 1, true, 70, historicalSnapshot);

        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));
        when(evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID))
                .thenReturn(List.of(storedResult));

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert
        assertEquals(1, results.size());
        EvaluationRuleResultDto result = results.get(0);
        assertEquals(EVALUATION_ID, result.getTransactionEvaluationId());
        assertEquals(301L, result.getRuleId());
        assertEquals(1, result.getRuleVersionNumber());
        assertEquals("Original Rule", result.getRuleName());
        assertTrue(result.isMatched());
        assertEquals(70, result.getWeightApplied());

        RuleSnapshot snapshot = result.getRuleSnapshot();
        assertNotNull(snapshot);
        assertEquals(301L, snapshot.getId());
        assertEquals("Original Rule", snapshot.getName());
        assertEquals(RuleType.SOFT, snapshot.getRuleType());
        assertEquals(70, snapshot.getWeight());
        assertTrue(snapshot.isActive());
        ConditionGroup root = assertInstanceOf(ConditionGroup.class, snapshot.getConditions());
        assertEquals("AND", root.getOperator());
        assertEquals(2, root.getChildren().size());
        assertEquals(new Condition("amount", "GT", 25000), root.getChildren().get(0));
        ConditionGroup nested = assertInstanceOf(ConditionGroup.class, root.getChildren().get(1));
        assertEquals("OR", nested.getOperator());
        assertEquals(2, nested.getChildren().size());
        assertEquals(new Condition("country", "EQ", "UG"), nested.getChildren().get(0));
        assertEquals(new Condition("currency", "EQ", "USD"), nested.getChildren().get(1));

        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verify(evaluationRuleResultRepository).findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository, evaluationRuleResultRepository);
    }

    @Test
    void shouldReturnEmptyListWhenEvaluationHasNoRuleResults() {
        // Arrange
        evaluation.setFraudScore(0L);
        evaluation.setFlagged(false);
        evaluation.setDecisionReason(DecisionReason.BELOW_THRESHOLD);
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID))
                .thenReturn(Optional.of(evaluation));
        when(evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID))
                .thenReturn(List.of());

        // Act
        List<EvaluationRuleResultDto> results = queryService.getEvaluationRuleResults(TRANSACTION_ID);

        // Assert
        assertNotNull(results);
        assertTrue(results.isEmpty());
        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId(TRANSACTION_ID);
        verify(evaluationRuleResultRepository).findEvaluationRuleResultsByTransactionEvaluation_Id(EVALUATION_ID);
        verifyNoMoreInteractions(transactionEvaluationRepository, evaluationRuleResultRepository);
    }

    @Test
    void shouldThrowExceptionBeforeQueryingRuleResultsWhenEvaluationDoesNotExist() {
        // Arrange
        when(transactionEvaluationRepository.findTransactionEvaluationByTransaction_TransactionId("TXN-MISSING"))
                .thenReturn(Optional.empty());

        // Act
        TransactionEvaluationNotFoundException exception = assertThrows(
                TransactionEvaluationNotFoundException.class,
                () -> queryService.getEvaluationRuleResults("TXN-MISSING"));

        // Assert
        assertEquals("TransactionEvaluation could not be found with transactionId: TXN-MISSING", exception.getMessage());
        verify(transactionEvaluationRepository).findTransactionEvaluationByTransaction_TransactionId("TXN-MISSING");
        verifyNoMoreInteractions(transactionEvaluationRepository);
        verifyNoInteractions(evaluationRuleResultRepository);
    }
}
