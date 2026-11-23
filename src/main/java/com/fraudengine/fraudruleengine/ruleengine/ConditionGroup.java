package com.fraudengine.fraudruleengine.ruleengine;

import java.util.List;

public class ConditionGroup implements RuleNode{
    private String operator;
    private List<RuleNode> children;

    public ConditionGroup() {}

    public ConditionGroup(String operator, List<RuleNode> children) {
        this.operator = operator;
        this.children = children;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public List<RuleNode> getChildren() {
        return children;
    }

    public void setChildren(List<RuleNode> children) {
        this.children = children;
    }
}
