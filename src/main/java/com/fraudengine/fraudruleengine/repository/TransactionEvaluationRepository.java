package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionEvaluationRepository extends JpaRepository<TransactionEvaluation, Long> {

}
