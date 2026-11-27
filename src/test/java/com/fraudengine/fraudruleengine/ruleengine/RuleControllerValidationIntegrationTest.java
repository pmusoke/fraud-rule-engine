package com.fraudengine.fraudruleengine.ruleengine;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * End-to-end tests for rule validation errors on POST /api/v1/rules: invalid rules submitted by an authorised
 * RULE_ADMIN are rejected with HTTP 400 and a client-safe message, while existing authentication and authorisation
 * rules continue to apply. Invalid rules are rejected before anything is persisted.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RuleControllerValidationIntegrationTest {

    private static final String RULES = "/api/v1/rules";

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void hardRuleWithWeightShouldReturnBadRequestWithMessage() throws Exception {
        // Arrange
        String body = """
                {"name":"Hard with weight","ruleType":"HARD","weight":10,"active":true,
                 "conditions":{"type":"CONDITION","field":"amount","operator":"GT","value":1000}}
                """;

        // Act
        var response = post(body, tokenFor("RULE_ADMIN"));

        // Assert
        assertBadRequest(response, "Hard rule should not have a weight");
    }

    @Test
    void softRuleWithoutWeightShouldReturnBadRequestWithMessage() throws Exception {
        String body = """
                {"name":"Soft without weight","ruleType":"SOFT","active":true,
                 "conditions":{"type":"CONDITION","field":"amount","operator":"GT","value":1000}}
                """;

        assertBadRequest(post(body, tokenFor("RULE_ADMIN")), "Weight must be positive for soft rule");
    }

    @Test
    void stringAmountShouldReturnBadRequestWithMessage() throws Exception {
        String body = """
                {"name":"String amount","ruleType":"HARD","active":true,
                 "conditions":{"type":"CONDITION","field":"amount","operator":"GT","value":"1000"}}
                """;

        assertBadRequest(post(body, tokenFor("RULE_ADMIN")), "Value: 1000 is invalid for field: amount");
    }

    @Test
    void emptyNestedGroupShouldReturnBadRequestWithMessage() throws Exception {
        String body = """
                {"name":"Empty nested group","ruleType":"SOFT","weight":20,"active":true,
                 "conditions":{"type":"GROUP","operator":"AND","children":[
                    {"type":"CONDITION","field":"country","operator":"EQ","value":"UG"},
                    {"type":"GROUP","operator":"OR","children":[]}]}}
                """;

        assertBadRequest(post(body, tokenFor("RULE_ADMIN")), "Condition group cannot be empty or null");
    }

    @Test
    void invalidEnumValueShouldReturnBadRequestWithMessage() throws Exception {
        String body = """
                {"name":"Invalid currency","ruleType":"SOFT","weight":20,"active":true,
                 "conditions":{"type":"CONDITION","field":"currency","operator":"EQ","value":"ABC"}}
                """;

        assertBadRequest(post(body, tokenFor("RULE_ADMIN")), "Currency ABC is not valid");
    }

    @Test
    void ruleViewerShouldStillBeForbiddenFromCreatingRules() throws Exception {
        String body = """
                {"name":"Viewer attempt","ruleType":"HARD","active":true,
                 "conditions":{"type":"CONDITION","field":"amount","operator":"GT","value":1000}}
                """;

        assertEquals(403, post(body, tokenFor("RULE_VIEWER")).statusCode());
    }

    @Test
    void unauthenticatedRequestShouldStillBeRejected() throws Exception {
        String body = """
                {"name":"Anonymous attempt","ruleType":"HARD","weight":10,"active":true,
                 "conditions":{"type":"CONDITION","field":"amount","operator":"GT","value":1000}}
                """;

        assertEquals(401, post(body, null).statusCode());
    }

    private void assertBadRequest(HttpResponse<String> response, String expectedMessage) {
        assertEquals(400, response.statusCode(), response.body());

        JsonNode json = objectMapper.readTree(response.body());
        assertEquals(400, json.get("status").asInt());
        assertEquals(expectedMessage, json.get("message").asString());
        assertFalse(json.has("trace"));
        assertFalse(json.has("exception"));
        assertFalse(response.body().contains("com.fraudengine"), "Response must not expose internal class names");
    }

    private String tokenFor(String... roles) {
        String token = "rule-validation-test-token";
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject("rule-validation-integration-test")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        return token;
    }

    private HttpResponse<String> post(String body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + RULES))
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
