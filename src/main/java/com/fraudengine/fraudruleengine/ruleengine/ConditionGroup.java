package com.fraudengine.fraudruleengine.ruleengine;

import java.util.List;
import java.util.Objects;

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

    // Implements structural equality so that Hibernate can compare JSONB objects by their contents rather than object
    // identity. prevents unnecessary database updates during dirty checking
    @Override
    public boolean equals(Object o) {

        if (this == o) {
            return true;
        }

        if (!(o instanceof ConditionGroup other)) {
            return false;
        }

        return Objects.equals(operator, other.operator) && Objects.equals(children, other.children);
    }

    // Generates a hash code based on the same fields used in equals(), ensuring compliance with Java's equals/hashCode
    // contract
    @Override
    public int hashCode() {
        return Objects.hash(operator, children);
    }
}
