package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.models.TransactionEvaluation;

public class TransactionEvaluationMapper {

    public static TransactionEvaluationDto mapToTransactionEvaluationDto(TransactionEvaluation transactionEvaluation) {

        TransactionEvaluationDto transactionEvaluationDto = new TransactionEvaluationDto();

        transactionEvaluationDto.setTransactionEvaluationId(transactionEvaluation.getId());
        transactionEvaluationDto.setTransactionId(transactionEvaluation.getTransaction().getTransactionId());
        transactionEvaluationDto.setFraudScore(transactionEvaluation.getFraudScore());
        transactionEvaluationDto.setFraudThresholdApplied(transactionEvaluation.getFraudThresholdApplied());
        transactionEvaluationDto.setFlagged(transactionEvaluation.isFlagged());
        transactionEvaluationDto.setDecisionReason(transactionEvaluation.getDecisionReason());
        transactionEvaluationDto.setEvaluatedAt(transactionEvaluation.getEvaluatedAt());

        return transactionEvaluationDto;
    }
}
