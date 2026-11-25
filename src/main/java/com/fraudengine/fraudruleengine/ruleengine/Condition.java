package com.fraudengine.fraudruleengine.ruleengine;

import java.util.Objects;

public class Condition implements RuleNode{
    private String field;
    private String operator;
    private Object value;

    public Condition() {

    }

    public Condition(String field, String operator, Object value) {
        this.field = field;
        this.operator = operator;
        this.value = value;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public Object getValue() {
        return value;
    }

    public void setValue(Object value) {
        this.value = value;
    }

    // Implements structural equality so that Hibernate can compare JSONB objects by their contents rather than object
    // identity. prevents unnecessary database updates during dirty checking
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (!(o instanceof Condition other)) {
            return false;
        }

        return Objects.equals(field, other.field) && Objects.equals(operator, other.operator) && Objects.equals(value, other.value);
    }

    // Generates a hash code based on the same fields used in equals(), ensuring compliance with Java's equals/hashCode
    // contract
    @Override
    public int hashCode() {
        return Objects.hash(field, operator, value);
    }
}
