package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.dto.RuleDto;
import com.fraudengine.fraudruleengine.dto.RuleResponseDto;
import com.fraudengine.fraudruleengine.dto.RuleVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateRuleDto;
import com.fraudengine.fraudruleengine.enums.RuleChangeType;
import com.fraudengine.fraudruleengine.exception.RuleVersionConflictException;
import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.models.RuleVersion;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import com.fraudengine.fraudruleengine.repository.RuleVersionRepository;
import com.fraudengine.fraudruleengine.ruleengine.RuleNode;
import com.fraudengine.fraudruleengine.ruleengine.RuleValidator;
import com.fraudengine.fraudruleengine.service.RuleService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.fraudengine.fraudruleengine.mapper.RuleMapper.mapToRule;
import static com.fraudengine.fraudruleengine.mapper.RuleMapper.mapToRuleDto;
import static com.fraudengine.fraudruleengine.mapper.RuleVersionMapper.mapToRuleVersionDto;
import static com.fraudengine.fraudruleengine.mapper.RuleMapper.mapToRuleResponseDto;

@Service
public class RuleServiceImpl implements RuleService {

    private static final Logger log = LoggerFactory.getLogger(RuleServiceImpl.class);

    private final RuleRepository ruleRepository;
    private final RuleValidator ruleValidator;
    private final RuleVersionRepository ruleVersionRepository;
    private final ObjectMapper objectMapper;

    public RuleServiceImpl(RuleRepository ruleRepository, RuleValidator ruleValidator, RuleVersionRepository ruleVersionRepository, ObjectMapper objectMapper) {
        this.ruleRepository = ruleRepository;
        this.ruleValidator = ruleValidator;
        this.ruleVersionRepository = ruleVersionRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public RuleDto createRule(RuleDto ruleDto) {

        // validate conditions, conditionGroups and metadata of the rule
        ruleValidator.validateRuleMetadata(ruleDto.getRuleType(), ruleDto.getWeight());
        ruleValidator.validateRule(ruleDto.getConditions());

        JwtAuthenticationToken authentication = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();

        String createdBy = authentication.getToken().getSubject();

        // map the DTO to the entity
        Rule rule = mapToRule(ruleDto);

        OffsetDateTime now = OffsetDateTime.now();

        rule.setCreatedAt(now);
        rule.setCreatedBy(createdBy);

        rule.setUpdatedAt(now);
        rule.setUpdatedBy(createdBy);

        // save the entity
        Rule savedRule = ruleRepository.save(rule);

        String json = objectMapper.writeValueAsString(savedRule.getConditions());

        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        RuleVersion ruleVersion = new RuleVersion(savedRule, savedRule.getVersionNumber(), savedRule.getName(), savedRule.getRuleType(), savedRule.getWeight(), savedRule.isActive(), copiedConditions, now, createdBy, authentication.getToken().getClaimAsString("preferred_username"), "Initial rule creation", RuleChangeType.CREATED);

        ruleVersionRepository.save(ruleVersion);

        log.atInfo()
                .addKeyValue("event", "RULE_CREATED")
                .addKeyValue("ruleId", savedRule.getId())
                .addKeyValue("ruleVersion", savedRule.getVersionNumber())
                .addKeyValue("ruleType", savedRule.getRuleType().name())
                .addKeyValue("active", savedRule.isActive())
                .log("Rule creation and version snapshot saved");


        // return the saved entity as a dto
        RuleDto savedRuleDto = mapToRuleDto(savedRule);

        return savedRuleDto;
    }

    @Override
    public List<RuleDto> getAllRules() {

        List<Rule> rules = ruleRepository.findAll();
        return rules.stream().map(rule -> mapToRuleDto(rule)).collect(Collectors.toList());
    }

    @Override
    public RuleDto getRuleById(Long ruleId) {
        Rule rule = ruleRepository.findById(ruleId).orElseThrow( () -> new IllegalArgumentException("Rule not found with ID: " + ruleId));
        return mapToRuleDto(rule);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RuleVersionDto> getRuleVersionHistory(Long ruleId) {

        // check that the rule exists
        ruleRepository.findById(ruleId).orElseThrow(() -> new IllegalArgumentException("Rule not found with ID: " + ruleId));

        // retrieve historical versions
        List<RuleVersion> versions = ruleVersionRepository.findByRule_IdOrderByVersionNumberDesc(ruleId);

        // convert RuleVersions into Dtos
        return versions.stream().map(version -> mapToRuleVersionDto(version)).collect(Collectors.toList());

    }

    @Override
    @Transactional
    public RuleResponseDto updateRule(Long ruleId, UpdateRuleDto updateRuleDto) {

        // obtain the rule
        Optional<Rule> obtainedRule = ruleRepository.findById(ruleId);

        // check if empty
        if (obtainedRule.isEmpty()) {
            throw new IllegalArgumentException("Rule could not be found with Id: " + ruleId);
        }

        Rule rule = obtainedRule.get();

        // get current version
        Integer currentVersion = rule.getVersionNumber();

        // get expected version
        Integer expectedVersion = updateRuleDto.getExpectedVersion();

        // versions should match
        if (!currentVersion.equals(expectedVersion)) {

            log.atWarn()
                    .addKeyValue("event", "RULE_VERSION_CONFLICT")
                    .addKeyValue("ruleId", ruleId)
                    .addKeyValue("expectedVersion", expectedVersion)
                    .addKeyValue("currentVersion", currentVersion)
                    .log("Rule update rejected due to version conflict");

            throw new RuleVersionConflictException("Rule version conflict. Expected version: " + expectedVersion + ", current version: " + currentVersion);
        }

        // validate the proposed rule configuration
        ruleValidator.validateRuleMetadata(updateRuleDto.getRuleType(), updateRuleDto.getWeight());
        ruleValidator.validateRule(updateRuleDto.getConditions());

        // update the existing rule configuration
        rule.setName(updateRuleDto.getName());
        rule.setRuleType(updateRuleDto.getRuleType());
        rule.setWeight(updateRuleDto.getWeight());
        rule.setActive(updateRuleDto.isActive());
        rule.setConditions(updateRuleDto.getConditions());
        rule.setVersionNumber(currentVersion+1);

        // obtain who updated the rule
        JwtAuthenticationToken authentication = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();

        String updatedBy = authentication.getToken().getSubject();

        // obtain the time of the update
        OffsetDateTime now = OffsetDateTime.now();

        rule.setUpdatedAt(now);
        rule.setUpdatedBy(updatedBy);

        // create a historical record of the updated rule
        String json = objectMapper.writeValueAsString(rule.getConditions());

        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        RuleVersion ruleVersion = new RuleVersion(rule, rule.getVersionNumber(), rule.getName(), rule.getRuleType(), rule.getWeight(), rule.isActive(), copiedConditions, now, updatedBy, authentication.getToken().getClaimAsString("preferred_username"), "Rule configuration updated", RuleChangeType.UPDATED);

        ruleVersionRepository.save(ruleVersion);

        log.atInfo()
                .addKeyValue("event", "RULE_UPDATED")
                .addKeyValue("ruleId", rule.getId())
                .addKeyValue("previousVersion", currentVersion)
                .addKeyValue("newVersion", rule.getVersionNumber())
                .addKeyValue("ruleType", rule.getRuleType().name())
                .addKeyValue("active", rule.isActive())
                .log("Rule update and version snapshot saved");

        return mapToRuleResponseDto(rule);

    }
}
