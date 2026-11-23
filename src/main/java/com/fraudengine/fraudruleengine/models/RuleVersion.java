package com.fraudengine.fraudruleengine.models;


import com.fraudengine.fraudruleengine.enums.RuleChangeType;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;

@Entity
@Table(name = "rule_versions")
public class RuleVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rule_id", nullable = false)
    private Rule rule;

    @Column(name="version_number", nullable = false)
    private Integer versionNumber;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name="rule_type", nullable = false)
    private RuleType ruleType;

    private Integer weight;

    @Column(nullable = false)
    private boolean active;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private RuleNode conditions;

    @Column(name="changed_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "changed_by_subject", nullable = false)
    private String changedBySubject;

    @Column(name = "changed_by_username")
    private String changedByUsername;

    @Column(name="change_reason")
    private String changeReason;

    @Enumerated(EnumType.STRING)
    @Column(name="change_type", nullable = false)
    private RuleChangeType changeType;

    protected RuleVersion() {
    }

    public RuleVersion(Rule rule, Integer versionNumber, String name, RuleType ruleType, Integer weight, boolean active, RuleNode conditions, OffsetDateTime createdAt, String changedBySubject, String changedByUsername, String changeReason, RuleChangeType changeType) {
        this.rule = rule;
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

    public Rule getRule() {
        return rule;
    }

    public Integer getVersionNumber() {
        return versionNumber;
    }

    public String getName() {
        return name;
    }

    public RuleType getRuleType() {
        return ruleType;
    }

    public Integer getWeight() {
        return weight;
    }

    public boolean isActive() {
        return active;
    }

    public RuleNode getConditions() {
        return conditions;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public String getChangedBySubject() {
        return changedBySubject;
    }

    public String getChangedByUsername() {
        return changedByUsername;
    }

    public String getChangeReason() {
        return changeReason;
    }

    public RuleChangeType getChangeType() {
        return changeType;
    }
}
