package com.fraudengine.fraudruleengine.dto;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class RuleDto {
    @NotBlank
    private String name;

    @NotNull
    private RuleType ruleType;

    @Schema(
            description = "Weight from 1 to 100 inclusive for SOFT rules. Must be null for HARD rules.",
            minimum = "1",
            maximum = "100",
            example = "40"
    )
    private Integer weight;

    private boolean active;

    @NotNull
    private RuleNode conditions;

    public RuleDto() {

    }

    public RuleDto(String name, RuleType ruleType, Integer weight ,boolean active, RuleNode conditions) {
        this.name = name;
        this.ruleType = ruleType;
        this.weight = weight;
        this.active = active;
        this.conditions = conditions;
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

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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
