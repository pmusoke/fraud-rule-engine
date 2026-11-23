package com.fraudengine.fraudruleengine.snapshots;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;


public class RuleSnapshot {

    private Long id;
    private String name;
    private RuleType ruleType;
    private Integer weight;
    private boolean active;
    private RuleNode conditions;

    public RuleSnapshot(Long id, String name, RuleType ruleType, Integer weight, boolean active, RuleNode conditions) {
        this.id = id;
        this.name = name;
        this.ruleType = ruleType;
        this.weight = weight;
        this.active = active;
        this.conditions = conditions;
    }

    public RuleSnapshot() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public RuleType getRuleType() {
        return ruleType;
    }

    public void setRuleType(RuleType ruleType) {
        this.ruleType = ruleType;
    }

    public Integer getWeight() {
        return weight;
    }

    public void setWeight(Integer weight) {
        this.weight = weight;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public RuleNode getConditions() {
        return conditions;
    }

    public void setConditions(RuleNode conditions) {
        this.conditions = conditions;
    }
}
