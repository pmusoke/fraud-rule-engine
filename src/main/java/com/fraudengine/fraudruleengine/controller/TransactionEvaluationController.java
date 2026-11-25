package com.fraudengine.fraudruleengine.controller;

import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationQueryService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transactions/{transactionId}/evaluation")
public class TransactionEvaluationController {

    private final TransactionEvaluationQueryService transactionEvaluationQueryService;

    public TransactionEvaluationController(TransactionEvaluationQueryService transactionEvaluationQueryService) {
        this.transactionEvaluationQueryService = transactionEvaluationQueryService;
    }

    @GetMapping
    public ResponseEntity<TransactionEvaluationDto> fetchTransactionEvaluation(@PathVariable("transactionId") String transactionId) {

        TransactionEvaluationDto transactionEvaluationDto = transactionEvaluationQueryService.getTransactionEvaluation(transactionId);

        return ResponseEntity.ok(transactionEvaluationDto);
    }

    @GetMapping("/rule-results")
    public ResponseEntity<List<EvaluationRuleResultDto>> fetchAllEvaluationRuleResults(@PathVariable("transactionId") String transactionId) {

        List<EvaluationRuleResultDto> evaluationRuleResultDtos = transactionEvaluationQueryService.getEvaluationRuleResults(transactionId);

        return ResponseEntity.ok(evaluationRuleResultDtos);
    }
}
