package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.models.Transaction;

public interface TransactionEvaluationService {

    TransactionEvaluationDto evaluateTransaction(Transaction transaction);
}
