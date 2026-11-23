package com.fraudengine.fraudruleengine.models;


import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name="evaluation_rule_results")
public class EvaluationRuleResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name="transaction_evaluation_id", nullable = false)
    private TransactionEvaluation transactionEvaluation;

    @ManyToOne
    @JoinColumn(name="rule_id", nullable = false)
    private Rule rule;

    @Column(name="rule_version_number", nullable = false)
    private Integer ruleVersionNumber;

    @Column(nullable = false)
    private boolean matched;

    private Integer weightApplied;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column( name = "rule_snapshot" ,columnDefinition = "jsonb", nullable = false)
    private RuleSnapshot ruleSnapshot;

    public EvaluationRuleResult(TransactionEvaluation transactionEvaluation, Rule rule, Integer ruleVersionNumber ,boolean matched, Integer weightApplied, RuleSnapshot ruleSnapshot) {
        this.transactionEvaluation = transactionEvaluation;
        this.rule = rule;
        this.ruleVersionNumber = ruleVersionNumber;
        this.matched = matched;
        this.weightApplied = weightApplied;
        this.ruleSnapshot = ruleSnapshot;

    }

    public EvaluationRuleResult() {
    }

    public Long getId() {
        return id;
    }

    public TransactionEvaluation getTransactionEvaluation() {
        return transactionEvaluation;
    }

    public void setTransactionEvaluation(TransactionEvaluation transactionEvaluation) {
        this.transactionEvaluation = transactionEvaluation;
    }

    public Rule getRule() {
        return rule;
    }

    public void setRule(Rule rule) {
        this.rule = rule;
    }

    public boolean isMatched() {
        return matched;
    }

    public void setMatched(boolean matched) {
        this.matched = matched;
    }

    public Integer getWeightApplied() {
        return weightApplied;
    }

    public void setWeightApplied(Integer weightApplied) {
        this.weightApplied = weightApplied;
    }

    public RuleSnapshot getRuleSnapshot() {
        return ruleSnapshot;
    }

    public void setRuleSnapshot(RuleSnapshot ruleSnapshot) {
        this.ruleSnapshot = ruleSnapshot;
    }

    public Integer getRuleVersionNumber() {
        return ruleVersionNumber;
    }

    public void setRuleVersionNumber(Integer ruleVersionNumber) {
        this.ruleVersionNumber = ruleVersionNumber;
    }
}
