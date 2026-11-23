package com.fraudengine.fraudruleengine.controller;

import com.fraudengine.fraudruleengine.dto.RuleDto;
import com.fraudengine.fraudruleengine.dto.RuleResponseDto;
import com.fraudengine.fraudruleengine.dto.RuleVersionDto;
import com.fraudengine.fraudruleengine.dto.UpdateRuleDto;
import com.fraudengine.fraudruleengine.service.RuleService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/rules")
public class RuleController {
    private final RuleService ruleService;

    @Autowired
    public RuleController(RuleService ruleService) {
        this.ruleService = ruleService;
    }

    @PostMapping
    public ResponseEntity<RuleDto> publish(@Valid @RequestBody RuleDto request) {

        RuleDto ruleDto = ruleService.createRule(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(ruleDto);


    }

    @GetMapping
    public ResponseEntity <List<RuleDto>> fetchAllRules() {

        List<RuleDto> ruleDtos = ruleService.getAllRules();

        return ResponseEntity.ok(ruleDtos);
    }

    @GetMapping("/{ruleId}")
    public ResponseEntity<RuleDto> fetchRule(@PathVariable("ruleId") Long ruleId) {

        RuleDto ruleDto = ruleService.getRuleById(ruleId);

        return ResponseEntity.ok(ruleDto);
    }

    @PutMapping("/{ruleId}")
    public ResponseEntity<RuleResponseDto> updateRule(@PathVariable("ruleId") Long ruleId, @Valid @RequestBody UpdateRuleDto request) {

        RuleResponseDto updateRule = ruleService.updateRule(ruleId, request);

        return ResponseEntity.ok(updateRule);
    }

    @GetMapping("/{ruleId}/versions")
    public ResponseEntity<List<RuleVersionDto>> getRuleVersionHistory(@PathVariable("ruleId") Long ruleId) {

        List<RuleVersionDto> versions = ruleService.getRuleVersionHistory(ruleId);

        return ResponseEntity.ok(versions);
    }
}
