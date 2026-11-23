package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.record.TransactionEvaluationInput;


public class TransactionFieldRetriever {

    public Object retrieve(TransactionEvaluationInput transactionEvaluationInput, String field) {

        if (field == null) {
            throw new IllegalArgumentException("Transaction field cannot be null.");
        }

        return switch (field) {
            case "customerId" -> transactionEvaluationInput.customerId();
            case "amount" -> transactionEvaluationInput.amount();
            case "currency" -> transactionEvaluationInput.currency();
            case "transactionType" -> transactionEvaluationInput.transactionType();
            case "timestamp" -> transactionEvaluationInput.timestamp();
            case "deviceId" -> transactionEvaluationInput.deviceId();
            case "deviceType" -> transactionEvaluationInput.deviceType();
            case "location" -> transactionEvaluationInput.location();
            case "country" -> transactionEvaluationInput.country();
            case "ipAddress" -> transactionEvaluationInput.ipAddress();
            case "merchantId" -> transactionEvaluationInput.merchantId();
            case "category" -> transactionEvaluationInput.category();

            default -> throw new IllegalArgumentException("unsupported transaction field: " + field);
        };

    }
}
