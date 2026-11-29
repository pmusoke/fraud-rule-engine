package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.enums.DecisionReason;
import com.fraudengine.fraudruleengine.enums.EvaluationStatus;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.Transaction;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.record.RuleEvaluationInput;
import com.fraudengine.fraudruleengine.record.RuleEvaluationOutcome;
import com.fraudengine.fraudruleengine.record.TransactionEvaluationInput;
import com.fraudengine.fraudruleengine.repository.EvaluationRuleResultRepository;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import com.fraudengine.fraudruleengine.repository.TransactionEvaluationRepository;
import com.fraudengine.fraudruleengine.ruleengine.RuleEvaluator;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationService;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import java.util.concurrent.CompletionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.fraudengine.fraudruleengine.mapper.TransactionEvaluationMapper.mapToTransactionEvaluationDto;

@Service
public class TransactionEvaluationServiceImpl implements TransactionEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(TransactionEvaluationServiceImpl.class);

    private final TransactionEvaluationRepository transactionEvaluationRepository;
    private final RuleRepository ruleRepository;
    private final RuleEvaluator ruleEvaluator;
    private final EvaluationRuleResultRepository evaluationRuleResultRepository;
    private final ObjectMapper objectMapper;
    private final Executor ruleEvaluationExecutor;
    private final FraudMetrics fraudMetrics;
    private final FraudConfigurationService fraudConfigurationService;

    public TransactionEvaluationServiceImpl(TransactionEvaluationRepository transactionEvaluationRepository, RuleRepository ruleRepository, RuleEvaluator ruleEvaluator, EvaluationRuleResultRepository evaluationRuleResultRepository, ObjectMapper objectMapper,@Qualifier("ruleEvaluationExecutor") Executor ruleEvaluationExecutor, FraudMetrics fraudMetrics, FraudConfigurationService fraudConfigurationService) {
        this.transactionEvaluationRepository = transactionEvaluationRepository;
        this.ruleRepository = ruleRepository;
        this.ruleEvaluator = ruleEvaluator;
        this.evaluationRuleResultRepository = evaluationRuleResultRepository;
        this.objectMapper = objectMapper;
        this.ruleEvaluationExecutor = ruleEvaluationExecutor;
        this.fraudMetrics = fraudMetrics;
        this.fraudConfigurationService = fraudConfigurationService;


    }

    @Override
    @Transactional
    public TransactionEvaluationDto evaluateTransaction(Transaction transaction) {

        // measurement of evaluation
        long startTimeNanos = System.nanoTime();

        // Capture the threshold once for the entire evaluation.
        final long fraudThreshold = fraudConfigurationService.getCurrentThreshold();

        // fetch the list of active rules
        List<Rule> activeRules = ruleRepository.findRulesByActive(true);

        log.atDebug()
                .addKeyValue("event", "TRANSACTION_EVALUATION_STARTED")
                .addKeyValue("transactionId", transaction.getTransactionId())
                .addKeyValue("activeRuleCount", activeRules.size())
                .log("Starting transaction fraud evaluation");

        TransactionEvaluationInput transactionEvaluationInput = prepareTransactionInput(transaction);

        List<RuleEvaluationInput> ruleEvaluationInputs = new ArrayList<>();

        for (int i = 0; i < activeRules.size(); i++) {

            Rule rule = activeRules.get(i);

            RuleEvaluationInput ruleEvaluationInput = prepareRuleInput(rule);

            ruleEvaluationInputs.add(ruleEvaluationInput);
        }

        // Store the asynchronous evaluation task for each active rule
        List<CompletableFuture<RuleEvaluationOutcome>> futures = new ArrayList<>();



        //
        for (int i=0; i < ruleEvaluationInputs.size(); i++) {

            // get the non-database copy of the rule
            RuleEvaluationInput ruleEvaluationInput = ruleEvaluationInputs.get(i);

            // future is a variable that can contain a result later
            CompletableFuture<RuleEvaluationOutcome> future = CompletableFuture.supplyAsync( () -> evaluateSingleRule(transactionEvaluationInput, ruleEvaluationInput), ruleEvaluationExecutor);

            // add the variable to the list
            futures.add(future);


        }

        // create an empty TransactionEvaluation Object
        TransactionEvaluation transactionEvaluation = new TransactionEvaluation();
        transactionEvaluation.setTransaction(transaction);

        // Initialize fraudScore and hardRuleMatched
        long fraudScore = 0L;
        boolean hardRuleMatched = false;



        // for each rule
        for (int i = 0; i < activeRules.size(); i++) {

            // obtain the rule
            Rule rule = activeRules.get(i);

            RuleEvaluationInput ruleEvaluationInput = ruleEvaluationInputs.get(i);

            CompletableFuture<RuleEvaluationOutcome> future = futures.get(i);

            RuleEvaluationOutcome ruleEvaluationOutcome;

            try {
                ruleEvaluationOutcome = future.join();
            } catch (CompletionException e) {

                log.atError()
                        .addKeyValue("event", "RULE_EVALUATION_FAILED")
                        .addKeyValue("transactionId", transaction.getTransactionId())
                        .addKeyValue("ruleId", ruleEvaluationInput.ruleId())
                        .addKeyValue("ruleVersion", ruleEvaluationInput.ruleVersionNumber())
                        .setCause(e.getCause())
                        .log("Rule evaluation failed");

                throw new RuleEvaluationException("Failed to evaluate rule: " + ruleEvaluationInput.name(), e.getCause());
            }

            if (ruleEvaluationOutcome.weightApplied() != null) {
                fraudScore += ruleEvaluationOutcome.weightApplied();
            }

            if (ruleEvaluationOutcome.ruleEvaluationInput().ruleType() == RuleType.HARD) {
                if (ruleEvaluationOutcome.matched()) {
                    hardRuleMatched = true;
                }
            }


            // create a evaluationRuleResult object
            EvaluationRuleResult evaluationRuleResult = new EvaluationRuleResult();
            evaluationRuleResult.setTransactionEvaluation(transactionEvaluation);
            evaluationRuleResult.setRule(rule);
            evaluationRuleResult.setMatched(ruleEvaluationOutcome.matched());
            evaluationRuleResult.setWeightApplied(ruleEvaluationOutcome.weightApplied());
            evaluationRuleResult.setRuleSnapshot(ruleEvaluationOutcome.snapshot());
            evaluationRuleResult.setRuleVersionNumber(ruleEvaluationOutcome.ruleEvaluationInput().ruleVersionNumber());

            // attach the result to the transactionEvaluation
            transactionEvaluation.addEvaluationRuleResult(evaluationRuleResult);

        }



        // determine flagged and decisionReason
        if (hardRuleMatched) {
            transactionEvaluation.setFlagged(true);
            transactionEvaluation.setDecisionReason(DecisionReason.HARD_RULE_MATCH);
        } else if (fraudScore >= fraudThreshold) {
            transactionEvaluation.setFlagged(true);
            transactionEvaluation.setDecisionReason(DecisionReason.SCORE_THRESHOLD_EXCEEDED);
        } else {
            transactionEvaluation.setFlagged(false);
            transactionEvaluation.setDecisionReason(DecisionReason.BELOW_THRESHOLD);
        }

        // set fraudScore, flagged, decisionReason and evaluatedAt
        transactionEvaluation.setFraudScore(fraudScore);
        transactionEvaluation.setFraudThresholdApplied(fraudThreshold);

        // set local date time for the evaluation
        transactionEvaluation.setEvaluatedAt(LocalDateTime.now());

        TransactionEvaluation savedTransactionEvaluation = transactionEvaluationRepository.save(transactionEvaluation);

        // save all EvaluationRuleResults
        List<EvaluationRuleResult> evaluationRuleResults = savedTransactionEvaluation.getEvaluationRuleResultList();
        evaluationRuleResultRepository.saveAll(evaluationRuleResults);

        // evaluation has been successfull
        transaction.setEvaluationStatus(EvaluationStatus.COMPLETED);

        // measurement of evaluation
        long durationNanos = System.nanoTime() - startTimeNanos;

        boolean flagged = savedTransactionEvaluation.isFlagged();

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {

                    @Override
                    public void afterCommit() {
                        try {
                            fraudMetrics.recordSuccessfulEvaluation(
                                    flagged, durationNanos);
                        } catch (RuntimeException e) {
                            log.atError()
                                    .addKeyValue("event", "METRIC_RECORDING_FAILED")
                                    .setCause(e)
                                    .log("Failed to record transaction evaluation metrics");
                        }
                    }
                }
        );

        log.atInfo()
                .addKeyValue("event", "TRANSACTION_EVALUATION_COMPLETED")
                .addKeyValue("transactionId", transaction.getTransactionId())
                .addKeyValue("fraudScore", savedTransactionEvaluation.getFraudScore())
                .addKeyValue("fraudThresholdApplied", savedTransactionEvaluation.getFraudThresholdApplied())
                .addKeyValue("flagged", savedTransactionEvaluation.isFlagged())
                .addKeyValue("decisionReason", savedTransactionEvaluation.getDecisionReason().name())
                .addKeyValue("rulesEvaluated", activeRules.size())
                .log("Transaction fraud evaluation completed");

        // return the TransactionEvaluationDto
        return mapToTransactionEvaluationDto(savedTransactionEvaluation);
    }



    private RuleEvaluationOutcome evaluateSingleRule(TransactionEvaluationInput transactionEvaluationInput, RuleEvaluationInput ruleEvaluationInput) {

        // obtain the rule condition
        RuleNode ruleCondition = ruleEvaluationInput.conditions();

        boolean matched = ruleEvaluator.evaluate(transactionEvaluationInput, ruleCondition);

        Integer weightApplied = 0;

        // update the fraud score or hardRuleMatched
        if (ruleEvaluationInput.ruleType() == RuleType.HARD) {
            weightApplied = null;
        }

        if (ruleEvaluationInput.ruleType() == RuleType.SOFT) {
            if (matched) {
                weightApplied = ruleEvaluationInput.weight();
            } else {
                weightApplied = 0;
            }
        }

        // create a rule snapshot
        RuleSnapshot ruleSnapshot = new RuleSnapshot();
        ruleSnapshot.setId(ruleEvaluationInput.ruleId());
        ruleSnapshot.setName(ruleEvaluationInput.name());
        ruleSnapshot.setRuleType(ruleEvaluationInput.ruleType());
        ruleSnapshot.setWeight(ruleEvaluationInput.weight());
        ruleSnapshot.setActive(ruleEvaluationInput.active());


        // serialize existing conditions into a JSON
        String json = objectMapper.writeValueAsString(ruleEvaluationInput.conditions());

        // deserialize the json into a new RuleNode object
        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        // assign the independent copy to the snapshot
        ruleSnapshot.setConditions(copiedConditions);

        RuleEvaluationOutcome ruleEvaluationOutcome = new RuleEvaluationOutcome(ruleEvaluationInput, matched, weightApplied, ruleSnapshot);

        return ruleEvaluationOutcome;


    }

    private RuleEvaluationInput prepareRuleInput(Rule rule) {

        // serialize existing conditions into a JSON
        String json = objectMapper.writeValueAsString(rule.getConditions());

        // deserialize the json into a new RuleNode object
        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        RuleEvaluationInput ruleEvaluationInput = new RuleEvaluationInput(rule.getId(), rule.getVersionNumber() ,rule.getName(), rule.getRuleType(), rule.getWeight(), rule.isActive(), copiedConditions);

        return ruleEvaluationInput;

    }

    private TransactionEvaluationInput prepareTransactionInput(Transaction transaction) {

        TransactionEvaluationInput transactionEvaluationInput = new TransactionEvaluationInput(transaction.getCustomerId(), transaction.getAmount(), transaction.getCurrency(), transaction.getTransactionType(), transaction.getTimestamp(), transaction.getDeviceId(), transaction.getDeviceType(), transaction.getLocation(), transaction.getCountry(), transaction.getIpAddress(), transaction.getMerchantId(), transaction.getCategory());

        return transactionEvaluationInput;
    }
}
