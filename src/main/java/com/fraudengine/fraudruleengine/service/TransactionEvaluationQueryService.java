package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;

import java.util.List;

public interface TransactionEvaluationQueryService {

    TransactionEvaluationDto getTransactionEvaluation(String transactionId);

    List<EvaluationRuleResultDto> getEvaluationRuleResults(String transactionId);
}
