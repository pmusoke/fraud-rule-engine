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

import static com.fraudengine.fraudruleengine.mapper.TransactionEvaluationMapper.mapToTransactionEvaluationDto;
import static com.fraudengine.fraudruleengine.mapper.EvaluationRuleResultMapper.mapToEvaluationRuleResultDto;

@Service
@Transactional(readOnly = true)
public class TransactionEvaluationQueryServiceImpl implements TransactionEvaluationQueryService {

    private final TransactionEvaluationRepository transactionEvaluationRepository;
    private final EvaluationRuleResultRepository evaluationRuleResultRepository;

    public TransactionEvaluationQueryServiceImpl(TransactionEvaluationRepository transactionEvaluationRepository, EvaluationRuleResultRepository evaluationRuleResultRepository) {
        this.transactionEvaluationRepository = transactionEvaluationRepository;
        this.evaluationRuleResultRepository = evaluationRuleResultRepository;
    }


    @Override
    public TransactionEvaluationDto getTransactionEvaluation(String transactionId) {

        TransactionEvaluation transactionEvaluation = findEvaluationOrThrow(transactionId);

        return mapToTransactionEvaluationDto(transactionEvaluation);
    }

    @Override
    public List<EvaluationRuleResultDto> getEvaluationRuleResults(String transactionId) {

        TransactionEvaluation transactionEvaluation = findEvaluationOrThrow(transactionId);

        List<EvaluationRuleResult> evaluationRuleResults = evaluationRuleResultRepository.findEvaluationRuleResultsByTransactionEvaluation_Id(transactionEvaluation.getId());

        return evaluationRuleResults.stream().map(evaluationRuleResult -> mapToEvaluationRuleResultDto(evaluationRuleResult)).collect(Collectors.toList());
    }

    private TransactionEvaluation findEvaluationOrThrow(String transactionId) {

        Optional<TransactionEvaluation> transactionEvaluationOptional =
                transactionEvaluationRepository
                        .findTransactionEvaluationByTransaction_TransactionId(transactionId);

        if (transactionEvaluationOptional.isEmpty()) {
            throw new TransactionEvaluationNotFoundException("TransactionEvaluation could not be found with transactionId: " + transactionId);
        }

        return transactionEvaluationOptional.get();
    }
}
