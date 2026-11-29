package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import com.fraudengine.fraudruleengine.enums.*;
import com.fraudengine.fraudruleengine.models.*;
import com.fraudengine.fraudruleengine.repository.*;
import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import com.fraudengine.fraudruleengine.service.TransactionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://localhost:5433/frauddb_test",
    "spring.kafka.listener.auto-startup=false"
})
@ActiveProfiles("test")
class FraudThresholdEvaluationIntegrationTest {
    @Autowired private FraudConfigurationService configurationService;
    @Autowired private TransactionService transactionService;
    @Autowired private TransactionRepository transactionRepository;
    @Autowired private TransactionEvaluationRepository evaluationRepository;
    @Autowired private EvaluationRuleResultRepository resultRepository;
    @Autowired private RuleRepository ruleRepository;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private final String firstId = "TXN-THRESHOLD-A-" + UUID.randomUUID();
    private final String secondId = "TXN-THRESHOLD-B-" + UUID.randomUUID();
    private Long ruleId;
    private boolean configurationChanged;

    @Test
    void shouldPersistAppliedThresholdAndPreserveHistoricalDecision() {
        assertEquals("frauddb_test", jdbc.queryForObject("SELECT current_database()", String.class));
        assertTrue(ruleRepository.findRulesByActive(true).isEmpty(), "Requires no active rules");
        assertEquals(70L, configurationService.getCurrentThreshold());
        assertEquals(1, configurationService.getConfiguration().getVersionNumber());
        assertEquals(1, configurationService.getConfigurationHistory().size());

        Rule rule = new Rule("Integration Test - Threshold", RuleType.SOFT, 80, true,
                new Condition("amount", "GT", 25000));
        rule.setCreatedAt(OffsetDateTime.now());
        rule.setUpdatedAt(OffsetDateTime.now());
        rule.setCreatedBy("integration-test");
        rule.setUpdatedBy("integration-test");
        ruleId = ruleRepository.saveAndFlush(rule).getId();

        Instant receivedAt = Instant.parse("2026-11-24T10:00:01Z");
        assertTrue(transactionService.createTransaction(request(firstId), receivedAt).newlyCreated());
        Long firstEvaluationId = assertEvaluation(firstId, 70L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED);

        Jwt jwt = Jwt.withTokenValue("test").header("alg", "none").subject("admin-subject")
                .claim("preferred_username", "admin").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
        configurationService.updateConfiguration(new UpdateFraudConfigurationDto(100L, 1, "Threshold integration test"));
        configurationChanged = true;
        SecurityContextHolder.clearContext();
        assertEquals(100L, configurationService.getCurrentThreshold());
        assertEquals(2, configurationService.getConfiguration().getVersionNumber());

        assertTrue(transactionService.createTransaction(request(secondId), receivedAt).newlyCreated());
        assertEvaluation(secondId, 100L, false, DecisionReason.BELOW_THRESHOLD);
        assertEquals(firstEvaluationId, assertEvaluation(firstId, 70L, true, DecisionReason.SCORE_THRESHOLD_EXCEEDED));

        var history = configurationService.getConfigurationHistory();
        assertEquals(2, history.size());
        assertEquals(2, history.get(0).getVersionNumber());
        assertEquals(100L, history.get(0).getFraudThreshold());
        assertEquals("admin-subject", history.get(0).getChangedBySubject());
        assertEquals("Threshold integration test", history.get(0).getChangeReason());
        assertEquals(1, history.get(1).getVersionNumber());
        assertEquals(70L, history.get(1).getFraudThreshold());
    }

    private Long assertEvaluation(String transactionId, long threshold, boolean flagged, DecisionReason reason) {
        var transaction = transactionRepository.findTransactionByTransactionId(transactionId).orElseThrow();
        assertEquals(EvaluationStatus.COMPLETED, transaction.getEvaluationStatus());
        var evaluations = evaluationRepository.findAll().stream()
                .filter(e -> transactionId.equals(e.getTransaction().getTransactionId())).toList();
        assertEquals(1, evaluations.size());
        var evaluation = evaluations.getFirst();
        assertEquals(80L, evaluation.getFraudScore());
        assertEquals(threshold, evaluation.getFraudThresholdApplied());
        assertEquals(flagged, evaluation.isFlagged());
        assertEquals(reason, evaluation.getDecisionReason());
        assertEquals(threshold, jdbc.queryForObject(
                "SELECT fraud_threshold_applied FROM transaction_evaluations WHERE id = ?", Long.class, evaluation.getId()));
        var results = resultRepository.findAll().stream()
                .filter(r -> evaluation.getId().equals(r.getTransactionEvaluation().getId())).toList();
        assertEquals(1, results.size());
        assertTrue(results.getFirst().isMatched());
        assertEquals(80, results.getFirst().getWeightApplied());
        return evaluation.getId();
    }

    private TransactionRequestDto request(String id) {
        TransactionRequestDto request = new TransactionRequestDto();
        request.setTransactionId(id);
        request.setCustomerId("CUSTOMER-001");
        request.setAmount(new BigDecimal("30000.00"));
        request.setCurrency(Currency.ZAR);
        request.setTransactionType(TransactionType.TRANSFER);
        request.setTimestamp(Instant.parse("2026-11-24T10:00:00Z"));
        return request;
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        if (!"frauddb_test".equals(jdbc.queryForObject("SELECT current_database()", String.class))) return;
        try {
            for (String id : List.of(firstId, secondId)) {
                for (var result : resultRepository.findAll()) {
                    if (id.equals(result.getTransactionEvaluation().getTransaction().getTransactionId()))
                        resultRepository.deleteById(result.getId());
                }
                for (var evaluation : evaluationRepository.findAll()) {
                    if (id.equals(evaluation.getTransaction().getTransactionId()))
                        evaluationRepository.deleteById(evaluation.getId());
                }
                transactionRepository.findTransactionByTransactionId(id).ifPresent(transactionRepository::delete);
            }
            if (ruleId != null) ruleRepository.deleteById(ruleId);
        } finally {
            if (configurationChanged) {
                new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                    jdbc.update("DELETE FROM fraud_configuration_versions WHERE configuration_id = 1");
                    jdbc.update("DELETE FROM fraud_configuration WHERE id = 1");
                    configurationService.initializeConfiguration();
                });
            }
        }
    }
}
