package com.fraudengine.fraudruleengine.service;

import com.fraudengine.fraudruleengine.dto.RuleDto;
import com.fraudengine.fraudruleengine.dto.RuleResponseDto;
import com.fraudengine.fraudruleengine.dto.RuleVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateRuleDto;

import java.util.List;

public interface RuleService {

    RuleDto createRule(RuleDto ruleDto);

    List<RuleDto> getAllRules();

    RuleDto getRuleById(Long ruleId);

    List<RuleVersionDto> getRuleVersionHistory(Long ruleId);

    RuleResponseDto updateRule(Long ruleId, UpdateRuleDto updateRuleDto);
}
