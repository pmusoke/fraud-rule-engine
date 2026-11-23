package com.fraudengine.fraudruleengine.models;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;
import jakarta.persistence.*;
import org.hibernate.type.SqlTypes;

import org.hibernate.annotations.JdbcTypeCode;

import java.time.OffsetDateTime;

@Entity
@Table(name = "rules")
public class Rule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name="version_number", nullable = false)
    private Integer versionNumber = 1;

    @Version
    @Column(name="lock_version", nullable = false)
    private Long lockVersion;

    @Column(name="created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name="created_by", nullable = false)
    private String createdBy;

    @Column(name="updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name="updated_by", nullable = false)
    private String updatedBy;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RuleType ruleType;

    private Integer weight;



    @Column(nullable = false)
    private boolean active;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private RuleNode conditions;

    public Rule(String name, RuleType ruleType, Integer weight, boolean active, RuleNode conditions) {
        this.name = name;
        this.ruleType = ruleType;
        this.weight = weight;
        this.active = active;
        this.conditions = conditions;
    }

    public Rule() {

    }

    public Long getId() {
        return id;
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

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public void setVersionNumber(Integer versionNumber) {
        this.versionNumber = versionNumber;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Long getLockVersion() {
        return lockVersion;
    }


}
