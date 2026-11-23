package com.fraudengine.fraudruleengine.dto;

import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;

public class EvaluationRuleResultDto {

    private Long transactionEvaluationId;
    private Long ruleId;
    private Integer ruleVersionNumber;
    private String ruleName;
    private boolean matched;
    private Integer weightApplied;
    private RuleSnapshot ruleSnapshot;

    public EvaluationRuleResultDto(Long transactionEvaluationId,Long ruleId, Integer ruleVersionNumber ,String ruleName ,boolean matched, Integer weightApplied, RuleSnapshot ruleSnapshot) {
        this.transactionEvaluationId = transactionEvaluationId;
        this.ruleId = ruleId;
        this.ruleVersionNumber = ruleVersionNumber;
        this.ruleName = ruleName;
        this.matched = matched;
        this.weightApplied = weightApplied;
        this.ruleSnapshot = ruleSnapshot;
    }

    public EvaluationRuleResultDto() {
    }

    public String getRuleName() {
        return ruleName;
    }

    public void setRuleName(String ruleName) {
        this.ruleName = ruleName;
    }

    public Long getTransactionEvaluationId() {
        return transactionEvaluationId;
    }

    public void setTransactionEvaluationId(Long transactionEvaluationId) {
        this.transactionEvaluationId = transactionEvaluationId;
    }

    public Long getRuleId() {
        return ruleId;
    }

    public void setRuleId(Long ruleId) {
        this.ruleId = ruleId;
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
