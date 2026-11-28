package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.dto.TransactionEvaluationDto;
import com.fraudengine.fraudruleengine.dto.EvaluationRuleResultDto;
import com.fraudengine.fraudruleengine.enums.DecisionReason;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.TransactionEvaluationNotFoundException;
import com.fraudengine.fraudruleengine.service.TransactionEvaluationQueryService;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class TransactionEvaluationControllerSecurityTest {

    private static final String TRANSACTION_ID = "TXN-SECURITY-001";
    private static final String SUMMARY = "/api/v1/transactions/" + TRANSACTION_ID + "/evaluation";
    private static final String DETAILS = SUMMARY + "/rule-results";

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private TransactionEvaluationQueryService queryService;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        when(queryService.getTransactionEvaluation(TRANSACTION_ID)).thenReturn(
                new TransactionEvaluationDto(42L, TRANSACTION_ID, 70L, true,
                        DecisionReason.SCORE_THRESHOLD_EXCEEDED,
                        LocalDateTime.of(2026, 11, 25, 10, 0)));
        RuleSnapshot snapshot = new RuleSnapshot(7L, "High Value", RuleType.SOFT,
                70, true, new Condition("amount", "GT", 25000));
        when(queryService.getEvaluationRuleResults(TRANSACTION_ID)).thenReturn(
                List.of(new EvaluationRuleResultDto(42L, 7L, 1, "High Value",
                        true, 70, snapshot)));
    }

    @Test
    void shouldRejectUnauthenticatedSummary() throws Exception {
        // Arrange
        String token = null;

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(401, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldRejectUnauthenticatedDetails() throws Exception {
        // Arrange
        String token = null;

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(401, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldAllowEvaluationViewerToReadSummary() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(queryService).getTransactionEvaluation(TRANSACTION_ID);
        var json = objectMapper.readTree(response.body());
        assertEquals(42L, json.get("transactionEvaluationId").asLong());
        assertEquals(TRANSACTION_ID, json.get("transactionId").asText());
        assertEquals(70L, json.get("fraudScore").asLong());
        assertTrue(json.get("flagged").asBoolean());
        assertEquals("SCORE_THRESHOLD_EXCEEDED", json.get("decisionReason").asText());
        assertEquals(LocalDateTime.of(2026, 11, 25, 10, 0), LocalDateTime.parse(json.get("evaluatedAt").asText()));
    }

    @Test
    void shouldDenyEvaluationViewerAccessToDetails() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldAllowFraudAnalystToReadSummary() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(queryService).getTransactionEvaluation(TRANSACTION_ID);
        var json = objectMapper.readTree(response.body());
        assertEquals(42L, json.get("transactionEvaluationId").asLong());
        assertEquals(TRANSACTION_ID, json.get("transactionId").asText());
        assertEquals(70L, json.get("fraudScore").asLong());
        assertTrue(json.get("flagged").asBoolean());
        assertEquals("SCORE_THRESHOLD_EXCEEDED", json.get("decisionReason").asText());
        assertEquals(LocalDateTime.of(2026, 11, 25, 10, 0), LocalDateTime.parse(json.get("evaluatedAt").asText()));
    }

    @Test
    void shouldAllowFraudAnalystToReadDetails() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(queryService).getEvaluationRuleResults(TRANSACTION_ID);
        var json = objectMapper.readTree(response.body());
        assertTrue(json.isArray());
        assertEquals(1, json.size());
        var result = json.get(0);
        assertEquals(42L, result.get("transactionEvaluationId").asLong());
        assertEquals(7L, result.get("ruleId").asLong());
        assertEquals(1, result.get("ruleVersionNumber").asInt());
        assertEquals("High Value", result.get("ruleName").asText());
        assertTrue(result.get("matched").asBoolean());
        assertEquals(70, result.get("weightApplied").asInt());
        assertEquals("CONDITION", result.get("ruleSnapshot").get("conditions").get("type").asText());
    }

    @Test
    void shouldDenyRuleAdminAccessToSummary() throws Exception {
        // Arrange
        String token = tokenFor("RULE_ADMIN");

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyRuleAdminAccessToDetails() throws Exception {
        // Arrange
        String token = tokenFor("RULE_ADMIN");

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyRuleViewerAccessToSummary() throws Exception {
        // Arrange
        String token = tokenFor("RULE_VIEWER");

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyRuleViewerAccessToDetails() throws Exception {
        // Arrange
        String token = tokenFor("RULE_VIEWER");

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyUserWithoutRolesAccessToSummary() throws Exception {
        // Arrange
        String token = tokenFor();

        // Act
        var response = request("GET", SUMMARY, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyUserWithoutRolesAccessToDetails() throws Exception {
        // Arrange
        String token = tokenFor();

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldDenyEvaluationViewerHeadRequestToDetails() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");

        // Act
        var response = request("HEAD", DETAILS, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(queryService);
    }

    @Test
    void shouldAllowEvaluationViewerHeadRequestToSummary() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");

        // Act
        var response = request("HEAD", SUMMARY, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(queryService).getTransactionEvaluation(TRANSACTION_ID);
        assertTrue(response.body().isEmpty());
    }

    @Test
    void shouldAllowFraudAnalystHeadRequestToDetails() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");

        // Act
        var response = request("HEAD", DETAILS, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(queryService).getEvaluationRuleResults(TRANSACTION_ID);
        assertTrue(response.body().isEmpty());
    }

    @Test
    void shouldReturnSafe404ForMissingSummary() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");
        when(queryService.getTransactionEvaluation(TRANSACTION_ID))
                .thenThrow(new TransactionEvaluationNotFoundException("Internal diagnostic message"));

        // Act
        var response = request("GET", SUMMARY + "?trace=true&message=true", token);

        // Assert
        assertEquals(404, response.statusCode());
        var json = objectMapper.readTree(response.body());
        assertEquals(404, json.get("status").asInt());
        assertFalse(json.has("trace"));
        assertFalse(response.body().contains("Internal diagnostic message"));
        verify(queryService).getTransactionEvaluation(TRANSACTION_ID);
    }

    @Test
    void shouldReturnSafe404ForMissingDetails() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");
        when(queryService.getEvaluationRuleResults(TRANSACTION_ID))
                .thenThrow(new TransactionEvaluationNotFoundException("Internal diagnostic message"));

        // Act
        var response = request("GET", DETAILS + "?trace=true&message=true", token);

        // Assert
        assertEquals(404, response.statusCode());
        var json = objectMapper.readTree(response.body());
        assertEquals(404, json.get("status").asInt());
        assertFalse(json.has("trace"));
        assertFalse(response.body().contains("Internal diagnostic message"));
        verify(queryService).getEvaluationRuleResults(TRANSACTION_ID);
    }

    @Test
    void shouldReturnEmptyArrayForEvaluationWithoutRuleResults() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");
        when(queryService.getEvaluationRuleResults(TRANSACTION_ID)).thenReturn(List.of());

        // Act
        var response = request("GET", DETAILS, token);

        // Assert
        assertEquals(200, response.statusCode());
        assertEquals("[]", response.body());
        verify(queryService).getEvaluationRuleResults(TRANSACTION_ID);
    }

    @Test
    void shouldRejectInvalidBearerToken() throws Exception {
        // Arrange
        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));

        // Act
        var response = request("GET", SUMMARY, "invalid-token");

        // Assert
        assertEquals(401, response.statusCode());
        verifyNoInteractions(queryService);
    }

    private String tokenFor(String... roles) {
        String token = "test-token";
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("integration-test")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        return token;
    }

    private HttpResponse<String> request(String method, String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json")
                .method(method, HttpRequest.BodyPublishers.noBody());

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
