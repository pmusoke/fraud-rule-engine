package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.exception.TransactionEvaluationNotFoundException;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import com.fraudengine.fraudruleengine.repository.EvaluationRuleResultRepository;
import com.fraudengine.fraudruleengine.repository.TransactionEvaluationRepository;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationQueryService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.fraudengine.fraudruleengine.mapper.TransactionEvaluationMapper.mapToTransactionEvaluationDto;
import static com.fraudengine.fraudruleengine.mapper.EvaluationRuleResultMapper.mapToEvaluationRuleResultDto;

@Service
@Transactional(readOnly = true)
public class TransactionEvaluationQueryServiceImpl implements TransactionEvaluationQueryService {

    private final TransactionEvaluationRepository transactionEvaluationRepository;
    private final EvaluationRuleResultRepository evaluationRuleResultRepository;
    private static final Logger log = LoggerFactory.getLogger(TransactionEvaluationQueryServiceImpl.class);

    public TransactionEvaluationQueryServiceImpl(TransactionEvaluationRepository transactionEvaluationRepository, EvaluationRuleResultRepository evaluationRuleResultRepository) {
        this.transactionEvaluationRepository = transactionEvaluationRepository;
        this.evaluationRuleResultRepository = evaluationRuleResultRepository;
    }


    @Override
    public TransactionEvaluationDto getTransactionEvaluation(String transactionId) {

        TransactionEvaluation transactionEvaluation = findEvaluationOrThrow(transactionId);

        TransactionEvaluationDto transactionEvaluationDto = mapToTransactionEvaluationDto(transactionEvaluation);

        log.atDebug()
                .addKeyValue("event", "TRANSACTION_EVALUATION_RETRIEVED")
                .addKeyValue("transactionId", transactionId)
                .addKeyValue("evaluationId", transactionEvaluation.getId())
                .log("Transaction evaluation retrieved");

        return transactionEvaluationDto;
    }

    @Override
    public List<EvaluationRuleResultDto> getEvaluationRuleResults(String transactionId) {

        TransactionEvaluation transactionEvaluation = findEvaluationOrThrow(transactionId);

        List<EvaluationRuleResult> evaluationRuleResults = evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(transactionEvaluation.getId());

        List<EvaluationRuleResultDto> evaluationRuleResultDtos = evaluationRuleResults.stream().map(evaluationRuleResult -> mapToEvaluationRuleResultDto(evaluationRuleResult)).collect(Collectors.toList());

        log.atDebug()
                .addKeyValue("event", "EVALUATION_RULE_RESULTS_RETRIEVED")
                .addKeyValue("transactionId", transactionId)
                .addKeyValue("evaluationId", transactionEvaluation.getId())
                .addKeyValue("ruleResultCount", evaluationRuleResults.size())
                .log("Evaluation rule results retrieved");

        return evaluationRuleResultDtos;
    }

    private TransactionEvaluation findEvaluationOrThrow(String transactionId) {

        Optional<TransactionEvaluation> transactionEvaluationOptional =
                transactionEvaluationRepository
                        .findTransactionEvaluationByTransaction_TransactionId(transactionId);

        if (transactionEvaluationOptional.isEmpty()) {
            log.atDebug()
                    .addKeyValue("event", "TRANSACTION_EVALUATION_NOT_FOUND")
                    .addKeyValue("transactionId", transactionId)
                    .log("Transaction evaluation not found");
            throw new TransactionEvaluationNotFoundException("TransactionEvaluation could not be found with transactionId: " + transactionId);
        }

        return transactionEvaluationOptional.get();
    }
}
