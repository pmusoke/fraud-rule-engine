package com.fraudengine.fraudruleengine.dto;

import com.fraudengine.fraudruleengine.enums.DecisionReason;

import java.time.LocalDateTime;

public class TransactionEvaluationDto {
    private Long transactionEvaluationId;
    private String transactionId;
    private Long fraudScore;
    private Long fraudThresholdApplied;
    private boolean flagged;
    private DecisionReason decisionReason;
    private LocalDateTime evaluatedAt;

    public TransactionEvaluationDto(Long transactionEvaluationId, String transactionId, Long fraudScore, boolean flagged, DecisionReason decisionReason, LocalDateTime evaluatedAt) {
        this.transactionEvaluationId = transactionEvaluationId;
        this.transactionId = transactionId;
        this.fraudScore = fraudScore;
        this.flagged = flagged;
        this.decisionReason = decisionReason;
        this.evaluatedAt = evaluatedAt;
    }

    public TransactionEvaluationDto() {
    }

    public Long getTransactionEvaluationId() {
        return transactionEvaluationId;
    }

    public void setTransactionEvaluationId(Long transactionEvaluationId) {
        this.transactionEvaluationId = transactionEvaluationId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public Long getFraudScore() {
        return fraudScore;
    }

    public void setFraudScore(Long fraudScore) {
        this.fraudScore = fraudScore;
    }

    public Long getFraudThresholdApplied() {
        return fraudThresholdApplied;
    }

    public void setFraudThresholdApplied(Long fraudThresholdApplied) {
        this.fraudThresholdApplied = fraudThresholdApplied;
    }

    public boolean isFlagged() {
        return flagged;
    }

    public void setFlagged(boolean flagged) {
        this.flagged = flagged;
    }

    public DecisionReason getDecisionReason() {
        return decisionReason;
    }

    public void setDecisionReason(DecisionReason decisionReason) {
        this.decisionReason = decisionReason;
    }

    public LocalDateTime getEvaluatedAt() {
        return evaluatedAt;
    }

    public void setEvaluatedAt(LocalDateTime evaluatedAt) {
        this.evaluatedAt = evaluatedAt;
    }
}
