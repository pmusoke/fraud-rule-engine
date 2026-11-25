package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.TransactionEvaluation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransactionEvaluationRepository extends JpaRepository<TransactionEvaluation, Long> {

    Optional<TransactionEvaluation> findTransactionEvaluationByTransaction_TransactionId(String transactionId);

}
