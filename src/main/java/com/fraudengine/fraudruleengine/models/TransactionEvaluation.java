package com.fraudengine.fraudruleengine.models;

import com.fraudengine.fraudruleengine.enums.DecisionReason;
import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "transaction_evaluations", uniqueConstraints = {
        @UniqueConstraint(name="uk_transaction_evaluations_transaction_id", columnNames = "transaction_id" )
})
public class TransactionEvaluation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name="transaction_id", nullable = false, unique = true)
    private Transaction transaction;

    @Column(nullable = false)
    private Long fraudScore;

    @Column(name = "fraud_threshold_applied")
    private Long fraudThresholdApplied;

    @Column(nullable = false)
    private boolean flagged;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DecisionReason decisionReason;

    @Column(nullable = false)
    private LocalDateTime evaluatedAt;


    @OneToMany(mappedBy = "transactionEvaluation")
    private List<EvaluationRuleResult> evaluationRuleResultList = new ArrayList<>();

    public TransactionEvaluation(Transaction transaction, Long fraudScore, boolean flagged, DecisionReason decisionReason, LocalDateTime evaluatedAt) {
        this.transaction = transaction;
        this.fraudScore = fraudScore;
        this.flagged = flagged;
        this.decisionReason = decisionReason;
        this.evaluatedAt = evaluatedAt;
    }

    public TransactionEvaluation() {
    }

    public Long getId() {
        return id;
    }

    public Transaction getTransaction() {
        return transaction;
    }

    public void setTransaction(Transaction transaction) {
        this.transaction = transaction;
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

    public List<EvaluationRuleResult> getEvaluationRuleResultList() {
        return evaluationRuleResultList;
    }


    public void addEvaluationRuleResult(EvaluationRuleResult evaluationRuleResult) {
        evaluationRuleResultList.add(evaluationRuleResult);
        evaluationRuleResult.setTransactionEvaluation(this);
    }
}
