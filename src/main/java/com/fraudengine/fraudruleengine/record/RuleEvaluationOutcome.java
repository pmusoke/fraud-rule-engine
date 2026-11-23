package com.fraudengine.fraudruleengine.record;

import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;

public record RuleEvaluationOutcome(RuleEvaluationInput ruleEvaluationInput, boolean matched, Integer weightApplied, RuleSnapshot snapshot) {
}
