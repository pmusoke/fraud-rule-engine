package com.fraudengine.fraudruleengine.repository;

import com.fraudengine.fraudruleengine.models.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findTransactionByTransactionId(String transactionId);

}
