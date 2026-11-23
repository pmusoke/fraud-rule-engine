package com.fraudengine.fraudruleengine.record;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;

public record RuleEvaluationInput(Long ruleId, Integer ruleVersionNumber ,String name, RuleType ruleType, Integer weight, boolean active, RuleNode conditions) {
}
