package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.enums.DecisionReason;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.repository.EvaluationRuleResultRepository;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import com.fraudengine.fraudruleengine.repository.TransactionEvaluationRepository;
import com.fraudengine.fraudruleengine.service.impl.TransactionEvaluationServiceImpl;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Executor;

import static org.mockito.Mockito.*;

import static org.junit.jupiter.api.Assertions.*;


public class TransactionEvaluationServiceImplTest {

    @Test
    void shouldRetrieveActiveRules() {

        //create a mocked repository
        RuleRepository ruleRepository = mock(RuleRepository.class);

        // create 2 rules
        Rule ruleOne = new Rule();
        ruleOne.setName("High Value Transaction");

        Rule ruleTwo = new Rule();
        ruleTwo.setName("Suspicious Country");

        // tell mockito what to return
        when(ruleRepository.findRulesByActive(true)).thenReturn(List.of(ruleOne, ruleTwo));

        // get the list of rules
        List<Rule> rules = ruleRepository.findRulesByActive(true);

        // verify that the list contains 2 rules
        assertEquals(2, rules.size());

    }

    @Test
    void shouldEvaluateTransaction() {

        TransactionEvaluationRepository transactionEvaluationRepository = mock(TransactionEvaluationRepository.class);

        RuleRepository ruleRepository = mock(RuleRepository.class);

        RuleEvaluator ruleEvaluator = new RuleEvaluator();

        EvaluationRuleResultRepository evaluationRuleResultRepository = mock(EvaluationRuleResultRepository.class);

        ObjectMapper objectMapper = new ObjectMapper();

        Executor testExecutor = Runnable::run;

        TransactionEvaluationServiceImpl transactionEvaluationServiceImpl = new TransactionEvaluationServiceImpl(transactionEvaluationRepository, ruleRepository, ruleEvaluator, evaluationRuleResultRepository, objectMapper, testExecutor);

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

        assertEquals(0, transactionEvaluationDto.getFraudScore());

        verify(evaluationRuleResultRepository).saveAll(anyList());

        ArgumentCaptor<TransactionEvaluation> evaluationCaptor = ArgumentCaptor.forClass(TransactionEvaluation.class);

        verify(transactionEvaluationRepository).save(evaluationCaptor.capture());

        TransactionEvaluation capturedEvaluation = evaluationCaptor.getValue();

        assertEquals(0, capturedEvaluation.getFraudScore());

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

        TransactionEvaluationServiceImpl transactionEvaluationService = new TransactionEvaluationServiceImpl(transactionEvaluationRepository, ruleRepository, ruleEvaluator, evaluationRuleResultRepository, objectMapper, testExecutor);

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
    }
}
