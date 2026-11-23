package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;

public class EvaluationRuleResultMapper {

    public static EvaluationRuleResultDto mapToEvaluationRuleResultDto(EvaluationRuleResult evaluationRuleResult) {

        EvaluationRuleResultDto evaluationRuleResultDto = new EvaluationRuleResultDto();

        evaluationRuleResultDto.setTransactionEvaluationId(evaluationRuleResult.getTransactionEvaluation().getId());
        evaluationRuleResultDto.setRuleId(evaluationRuleResult.getRule().getId());
        evaluationRuleResultDto.setRuleVersionNumber(evaluationRuleResult.getRuleVersionNumber());
        evaluationRuleResultDto.setRuleName(evaluationRuleResult.getRuleSnapshot().getName());
        evaluationRuleResultDto.setMatched(evaluationRuleResult.isMatched());
        evaluationRuleResultDto.setWeightApplied(evaluationRuleResult.getWeightApplied());
        evaluationRuleResultDto.setRuleSnapshot(evaluationRuleResult.getRuleSnapshot());

        return evaluationRuleResultDto;
    }
}
