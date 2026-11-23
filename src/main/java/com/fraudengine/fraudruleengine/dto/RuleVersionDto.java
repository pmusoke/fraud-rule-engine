package com.fraudengine.fraudruleengine.dto;

import com.fraudengine.fraudruleengine.enums.RuleChangeType;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;

import java.time.OffsetDateTime;

public class RuleVersionDto {

    private Long id;
    private Long ruleId;
    private Integer versionNumber;

    private String name;
    private RuleType ruleType;
    private Integer weight;
    private boolean active;
    private RuleNode conditions;


    private OffsetDateTime createdAt;
    private String changedBySubject;
    private String changedByUsername;
    private String changeReason;
    private RuleChangeType changeType;

    public RuleVersionDto() {
    }

    public RuleVersionDto(Long id, Long ruleId, Integer versionNumber, String name, RuleType ruleType, Integer weight, boolean active, RuleNode conditions, OffsetDateTime createdAt, String changedBySubject, String changedByUsername, String changeReason, RuleChangeType changeType) {
        this.id = id;
        this.ruleId = ruleId;
        this.versionNumber = versionNumber;
        this.name = name;
        this.ruleType = ruleType;
        this.weight = weight;
        this.active = active;
        this.conditions = conditions;
        this.createdAt = createdAt;
        this.changedBySubject = changedBySubject;
        this.changedByUsername = changedByUsername;
        this.changeReason = changeReason;
        this.changeType = changeType;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRuleId() {
        return ruleId;
    }

    public void setRuleId(Long ruleId) {
        this.ruleId = ruleId;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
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

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getChangedBySubject() {
        return changedBySubject;
    }

    public void setChangedBySubject(String changedBySubject) {
        this.changedBySubject = changedBySubject;
    }

    public String getChangedByUsername() {
        return changedByUsername;
    }

    public void setChangedByUsername(String changedByUsername) {
        this.changedByUsername = changedByUsername;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public void setChangeReason(String changeReason) {
        this.changeReason = changeReason;
    }

    public RuleChangeType getChangeType() {
        return changeType;
    }

    public void setChangeType(RuleChangeType changeType) {
        this.changeType = changeType;
    }
}
