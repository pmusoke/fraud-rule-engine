package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.service.FraudConfigurationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * End-to-end REST, security and persistence tests for the fraud configuration endpoints. Requests go through the
 * real HTTP stack, Spring Security, Jackson 3, Bean Validation, the service and the isolated frauddb_test database;
 * only JWT decoding is mocked, following the existing controller security tests.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FraudConfigurationControllerIntegrationTest {

    private static final String CONFIGURATION = "/api/v1/fraud-configuration";
    private static final String VERSIONS = CONFIGURATION + "/versions";
    private static final String VALID_UPDATE =
            "{\"fraudThreshold\":100,\"expectedVersion\":1,\"changeReason\":\"Raise threshold\"}";

    // Fragments that would indicate internal exception details leaking to clients.
    private static final List<String> INTERNAL_DETAIL_MARKERS = List.of(
            "tools.jackson", "com.fraudengine", "Exception", "Deserializer", "java.lang", "trace", "\tat ");

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private FraudConfigurationService fraudConfigurationService;

    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        // Refuse destructive cleanup outside the dedicated test database.
        assertEquals("frauddb_test", jdbc.queryForObject("SELECT current_database()", String.class));
        resetConfiguration();
    }

    @AfterEach
    void tearDown() {
        if ("frauddb_test".equals(jdbc.queryForObject("SELECT current_database()", String.class))) {
            resetConfiguration();
        }
    }

    // ---------------------------------------------------------------------
    // Authorised access
    // ---------------------------------------------------------------------

    @ParameterizedTest(name = "{0} can read the configuration")
    @ValueSource(strings = {"RULE_ADMIN", "RULE_VIEWER"})
    void shouldAllowReadingConfiguration(String role) throws Exception {

        var response = request("GET", CONFIGURATION, tokenFor(role), null);

        assertEquals(200, response.statusCode(), response.body());
        JsonNode json = objectMapper.readTree(response.body());
        assertEquals(70L, json.get("fraudThreshold").asLong());
        assertEquals(1, json.get("versionNumber").asInt());
        assertEquals("SYSTEM", json.get("updatedBySubject").asText());
        assertEquals("SYSTEM", json.get("updatedByUsername").asText());
        assertTrue(json.hasNonNull("updatedAt"));
    }

    @ParameterizedTest(name = "{0} can read the configuration history")
    @ValueSource(strings = {"RULE_ADMIN", "RULE_VIEWER"})
    void shouldAllowReadingHistory(String role) throws Exception {

        var response = request("GET", VERSIONS, tokenFor(role), null);

        assertEquals(200, response.statusCode(), response.body());
        JsonNode json = objectMapper.readTree(response.body());
        assertEquals(1, json.size());
        assertEquals(1, json.get(0).get("versionNumber").asInt());
        assertEquals(70L, json.get(0).get("fraudThreshold").asLong());
        assertEquals("Initial configuration", json.get(0).get("changeReason").asText());
    }

    @Test
    void shouldAllowRuleAdminToUpdateAndPreserveHistoryAndAudit() throws Exception {

        var response = request("PUT", CONFIGURATION, tokenForUser("admin-subject", "admin.user", "RULE_ADMIN"),
                "{\"fraudThreshold\":9007199254740991,\"expectedVersion\":1,\"changeReason\":\"  Raise to maximum  \"}");

        assertEquals(200, response.statusCode(), response.body());
        JsonNode updated = objectMapper.readTree(response.body());
        assertEquals(9_007_199_254_740_991L, updated.get("fraudThreshold").asLong());
        assertEquals(2, updated.get("versionNumber").asInt());
        assertEquals("admin-subject", updated.get("updatedBySubject").asText());
        assertEquals("admin.user", updated.get("updatedByUsername").asText());

        // persisted configuration
        assertEquals(9_007_199_254_740_991L, fraudConfigurationService.getCurrentThreshold());

        // history: newest first, initial version preserved
        JsonNode history = objectMapper.readTree(request("GET", VERSIONS, tokenFor("RULE_VIEWER"), null).body());
        assertEquals(2, history.size());

        JsonNode latest = history.get(0);
        assertEquals(2, latest.get("versionNumber").asInt());
        assertEquals(9_007_199_254_740_991L, latest.get("fraudThreshold").asLong());
        assertEquals("admin-subject", latest.get("changedBySubject").asText());
        assertEquals("admin.user", latest.get("changedByUsername").asText());
        assertEquals("Raise to maximum", latest.get("changeReason").asText());
        assertTrue(latest.hasNonNull("changedAt"));

        JsonNode initial = history.get(1);
        assertEquals(1, initial.get("versionNumber").asInt());
        assertEquals(70L, initial.get("fraudThreshold").asLong());
        assertEquals("SYSTEM", initial.get("changedBySubject").asText());
        assertEquals("Initial configuration", initial.get("changeReason").asText());
    }

    // ---------------------------------------------------------------------
    // Authentication and authorisation failures
    // ---------------------------------------------------------------------

    static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of("GET", CONFIGURATION, null),
                Arguments.of("GET", VERSIONS, null),
                Arguments.of("PUT", CONFIGURATION, VALID_UPDATE));
    }

    static Stream<Arguments> forbiddenRoleRequests() {
        return Stream.of("FRAUD_ANALYST", "EVALUATION_VIEWER", "NO_ROLES")
                .flatMap(role -> endpoints().map(endpoint -> Arguments.of(role, endpoint.get()[0], endpoint.get()[1], endpoint.get()[2])));
    }

    @ParameterizedTest(name = "{0} is forbidden from {1} {2}")
    @MethodSource("forbiddenRoleRequests")
    void shouldForbidRolesWithoutConfigurationAccess(String role, String method, String path, String body) throws Exception {

        String token = "NO_ROLES".equals(role) ? tokenFor() : tokenFor(role);

        var response = request(method, path, token, body);

        assertEquals(403, response.statusCode());
        assertConfigurationUnchanged();
    }

    @Test
    void shouldForbidRuleViewerFromUpdating() throws Exception {

        var response = request("PUT", CONFIGURATION, tokenFor("RULE_VIEWER"), VALID_UPDATE);

        assertEquals(403, response.statusCode());
        assertConfigurationUnchanged();
    }

    @ParameterizedTest(name = "RULE_ADMIN is forbidden from {0}")
    @ValueSource(strings = {"POST", "PATCH", "DELETE"})
    void shouldDenyUnsupportedMethodsEvenForRuleAdmin(String method) throws Exception {

        var response = request(method, CONFIGURATION, tokenFor("RULE_ADMIN"), VALID_UPDATE);

        assertEquals(403, response.statusCode());
        assertConfigurationUnchanged();
    }

    @ParameterizedTest(name = "unauthenticated {0} {1} is rejected")
    @MethodSource("endpoints")
    void shouldRejectUnauthenticatedRequests(String method, String path, String body) throws Exception {

        var response = request(method, path, null, body);

        assertEquals(401, response.statusCode());
        assertConfigurationUnchanged();
    }

    @ParameterizedTest(name = "invalid token on {0} {1} is rejected")
    @MethodSource("endpoints")
    void shouldRejectInvalidBearerToken(String method, String path, String body) throws Exception {

        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));

        var response = request(method, path, "invalid-token", body);

        assertEquals(401, response.statusCode());
        assertConfigurationUnchanged();
    }

    // ---------------------------------------------------------------------
    // Invalid requests
    // ---------------------------------------------------------------------

    static Stream<Arguments> invalidUpdates() {
        return Stream.of(
                Arguments.of("zero threshold", "{\"fraudThreshold\":0,\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("negative threshold", "{\"fraudThreshold\":-5,\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("null threshold", "{\"fraudThreshold\":null,\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("missing threshold", "{\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("threshold above maximum", "{\"fraudThreshold\":9007199254740992,\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("threshold of Long.MAX_VALUE", "{\"fraudThreshold\":9223372036854775807,\"expectedVersion\":1,\"changeReason\":\"r\"}", "fraudThreshold"),
                Arguments.of("zero expectedVersion", "{\"fraudThreshold\":100,\"expectedVersion\":0,\"changeReason\":\"r\"}", "expectedVersion"),
                Arguments.of("negative expectedVersion", "{\"fraudThreshold\":100,\"expectedVersion\":-1,\"changeReason\":\"r\"}", "expectedVersion"),
                Arguments.of("missing expectedVersion", "{\"fraudThreshold\":100,\"changeReason\":\"r\"}", "expectedVersion"),
                Arguments.of("blank changeReason", "{\"fraudThreshold\":100,\"expectedVersion\":1,\"changeReason\":\"  \"}", "changeReason"),
                Arguments.of("missing changeReason", "{\"fraudThreshold\":100,\"expectedVersion\":1}", "changeReason"),
                Arguments.of("changeReason too long", "{\"fraudThreshold\":100,\"expectedVersion\":1,\"changeReason\":\"" + "x".repeat(256) + "\"}", "changeReason"));
    }

    @ParameterizedTest(name = "{0} returns 400")
    @MethodSource("invalidUpdates")
    void shouldRejectInvalidConfigurationRequests(String scenario, String body, String invalidField) throws Exception {

        var response = request("PUT", CONFIGURATION, tokenFor("RULE_ADMIN"), body);

        assertEquals(400, response.statusCode(), response.body());
        JsonNode json = objectMapper.readTree(response.body());
        assertEquals(400, json.get("status").asInt());
        assertEquals("Fraud configuration validation failed", json.get("message").asText());
        assertTrue(json.get("fieldErrors").has(invalidField), response.body());
        assertNoInternalDetails(response.body());
        assertConfigurationUnchanged();
    }

    @ParameterizedTest(name = "malformed body {0} returns 400")
    @ValueSource(strings = {
            "{\"fraudThreshold\":70.0,\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":70.5,\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":7e1,\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":\"70\",\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":true,\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":9223372036854775808,\"expectedVersion\":1,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":100,\"expectedVersion\":1.5,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":100,\"expectedVersion\":\"1\",\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":100,\"expectedVersion\":2147483648,\"changeReason\":\"r\"}",
            "{\"fraudThreshold\":100,",
            ""
    })
    void shouldRejectMalformedNumericInputWithoutInternalDetails(String body) throws Exception {

        var response = request("PUT", CONFIGURATION, tokenFor("RULE_ADMIN"), body);

        assertEquals(400, response.statusCode(), response.body());
        assertNoInternalDetails(response.body());
        assertConfigurationUnchanged();
    }

    @Test
    void shouldRejectStaleExpectedVersionWithConflict() throws Exception {

        String token = tokenFor("RULE_ADMIN");
        assertEquals(200, request("PUT", CONFIGURATION, token, VALID_UPDATE).statusCode());

        // A second client still holding version 1
        var response = request("PUT", CONFIGURATION, token,
                "{\"fraudThreshold\":120,\"expectedVersion\":1,\"changeReason\":\"Stale update\"}");

        assertEquals(409, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        JsonNode json = objectMapper.readTree(response.body());
        assertEquals(3, json.size(), response.body());
        assertEquals(409, json.get("status").asInt());
        assertEquals("Conflict", json.get("error").asText());
        assertEquals("Fraud configuration version conflict. Expected version: 1, current version: 2", json.get("message").asText());
        assertNoInternalDetails(response.body());
        assertEquals(100L, fraudConfigurationService.getCurrentThreshold());
        assertEquals(2, fraudConfigurationService.getConfiguration().getVersionNumber());
        assertEquals(2L, historyCount());
    }

    // ---------------------------------------------------------------------
    // OpenAPI documentation
    // ---------------------------------------------------------------------

    @Test
    void shouldDocumentConfigurationEndpointsAndThresholdRange() throws Exception {

        var response = request("GET", "/v3/api-docs", null, null);

        assertEquals(200, response.statusCode());
        JsonNode docs = objectMapper.readTree(response.body());

        JsonNode configuration = docs.get("paths").get(CONFIGURATION);
        assertNotNull(configuration.get("get"));
        assertNotNull(configuration.get("put"));
        assertNotNull(docs.get("paths").get(VERSIONS).get("get"));
        for (String status : List.of("200", "400", "401", "403", "409")) {
            assertTrue(configuration.get("put").get("responses").has(status), "PUT documents " + status);
        }

        JsonNode threshold = docs.get("components").get("schemas").get("UpdateFraudConfigurationDto")
                .get("properties").get("fraudThreshold");
        assertEquals("integer", threshold.get("type").asText(), threshold.toString());
        assertEquals("int64", threshold.get("format").asText());
        assertEquals(1L, threshold.get("minimum").asLong());
        assertEquals(9_007_199_254_740_991L, threshold.get("maximum").asLong());

        JsonNode properties = docs.get("components").get("schemas").get("UpdateFraudConfigurationDto").get("properties");
        assertEquals("integer", properties.get("expectedVersion").get("type").asText(), properties.toString());
        assertEquals(1L, properties.get("expectedVersion").get("minimum").asLong());
        assertEquals(255, properties.get("changeReason").get("maxLength").asInt());
    }

    // ---------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------

    private void resetConfiguration() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.update("DELETE FROM fraud_configuration_versions WHERE configuration_id = 1");
            jdbc.update("DELETE FROM fraud_configuration WHERE id = 1");
        });
        fraudConfigurationService.initializeConfiguration();
    }

    private long historyCount() {
        return jdbc.queryForObject("SELECT count(*) FROM fraud_configuration_versions WHERE configuration_id = 1", Long.class);
    }

    private void assertConfigurationUnchanged() {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT fraud_threshold, version_number, lock_version, updated_by_subject FROM fraud_configuration WHERE id = 1");
        assertEquals(70L, ((Number) row.get("fraud_threshold")).longValue());
        assertEquals(1, ((Number) row.get("version_number")).intValue());
        assertEquals(0L, ((Number) row.get("lock_version")).longValue());
        assertEquals("SYSTEM", row.get("updated_by_subject"));
        assertEquals(1L, historyCount());
    }

    private static void assertNoInternalDetails(String body) {
        for (String marker : INTERNAL_DETAIL_MARKERS) {
            assertFalse(body.contains(marker), "response exposes '" + marker + "': " + body);
        }
    }

    private String tokenFor(String... roles) {
        return tokenForUser("integration-test", "integration.user", roles);
    }

    private String tokenForUser(String subject, String username, String... roles) {
        String token = "token-" + subject + "-" + String.join("-", roles);
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .subject(subject)
                .claim("preferred_username", username)
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        when(jwtDecoder.decode(token)).thenReturn(jwt);
        return token;
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json")
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));

        if (body != null) {
            builder.header("Content-Type", "application/json");
        }

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
