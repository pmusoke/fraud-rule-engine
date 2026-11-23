package com.fraudengine.fraudruleengine.mapper;

import com.fraudengine.fraudruleengine.dto.RuleVersionDto;
import com.fraudengine.fraudruleengine.models.RuleVersion;

public class RuleVersionMapper {

    public static RuleVersionDto mapToRuleVersionDto(RuleVersion ruleVersion) {

        RuleVersionDto ruleVersionDto = new RuleVersionDto();

        ruleVersionDto.setId(ruleVersion.getId());
        ruleVersionDto.setRuleId(ruleVersion.getRule().getId());
        ruleVersionDto.setVersionNumber(ruleVersion.getVersionNumber());

        ruleVersionDto.setName(ruleVersion.getName());
        ruleVersionDto.setRuleType(ruleVersion.getRuleType());
        ruleVersionDto.setWeight(ruleVersion.getWeight());
        ruleVersionDto.setActive(ruleVersion.isActive());
        ruleVersionDto.setConditions(ruleVersion.getConditions());

        ruleVersionDto.setCreatedAt(ruleVersion.getCreatedAt());
        ruleVersionDto.setChangedBySubject(ruleVersion.getChangedBySubject());
        ruleVersionDto.setChangedByUsername(ruleVersion.getChangedByUsername());
        ruleVersionDto.setChangeReason(ruleVersion.getChangeReason());
        ruleVersionDto.setChangeType(ruleVersion.getChangeType());

        return ruleVersionDto;
    }
}
