package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.RuleDto;
import com.fraudengine.fraudruleengine.dto.RuleResponseDto;
import com.fraudengine.fraudruleengine.models.Rule;

public class RuleMapper {

    public static Rule mapToRule(RuleDto ruleDto) {

        Rule rule = new Rule();

        rule.setName(ruleDto.getName());
        rule.setRuleType(ruleDto.getRuleType());
        rule.setWeight(ruleDto.getWeight());
        rule.setActive(ruleDto.isActive());
        rule.setConditions(ruleDto.getConditions());

        return rule;

    }

    public static RuleDto mapToRuleDto(Rule rule) {

        RuleDto ruleDto = new RuleDto();

        ruleDto.setName(rule.getName());
        ruleDto.setRuleType(rule.getRuleType());
        ruleDto.setWeight(rule.getWeight());
        ruleDto.setActive(rule.isActive());
        ruleDto.setConditions(rule.getConditions());

        return ruleDto;
    }

    public static RuleResponseDto mapToRuleResponseDto(Rule rule) {

        RuleResponseDto ruleResponseDto = new RuleResponseDto();

        ruleResponseDto.setId(rule.getId());
        ruleResponseDto.setVersionNumber(rule.getVersionNumber());

        ruleResponseDto.setCreatedAt(rule.getCreatedAt());
        ruleResponseDto.setCreatedBy(rule.getCreatedBy());
        ruleResponseDto.setUpdatedAt(rule.getUpdatedAt());
        ruleResponseDto.setUpdatedBy(rule.getUpdatedBy());

        ruleResponseDto.setName(rule.getName());
        ruleResponseDto.setRuleType(rule.getRuleType());
        ruleResponseDto.setWeight(rule.getWeight());
        ruleResponseDto.setActive(rule.isActive());
        ruleResponseDto.setConditions(rule.getConditions());

        return ruleResponseDto;
    }
}
