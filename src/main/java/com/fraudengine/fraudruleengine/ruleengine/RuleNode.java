package com.fraudengine.fraudruleengine.ruleengine;


import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Condition.class, name="CONDITION"),
        @JsonSubTypes.Type(value = ConditionGroup.class, name = "GROUP")
})
public interface RuleNode {
}
