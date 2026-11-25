package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.EvaluationRuleResult;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EvaluationRuleResultRepository extends JpaRepository<EvaluationRuleResult, Long> {

    List<EvaluationRuleResult> findEvaluationRuleResultsByTransactionEvaluation_Id(Long id);

}
