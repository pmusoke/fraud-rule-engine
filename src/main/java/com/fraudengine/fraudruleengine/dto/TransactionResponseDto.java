package com.fraudengine.fraudruleengine.dto;

import com.fraudengine.fraudruleengine.enums.EvaluationStatus;

import java.time.Instant;

public class TransactionResponseDto {

    private String transactionId;
    private Instant receivedAt;
    private EvaluationStatus evaluationStatus;

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(Instant receivedAt) {
        this.receivedAt = receivedAt;
    }

    public EvaluationStatus getEvaluationStatus() {
        return evaluationStatus;
    }

    public void setEvaluationStatus(EvaluationStatus evaluationStatus) {
        this.evaluationStatus = evaluationStatus;
    }
}
