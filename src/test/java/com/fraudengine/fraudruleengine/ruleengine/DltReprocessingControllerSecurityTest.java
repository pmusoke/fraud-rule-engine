
package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.service.DltReprocessingService;
import com.fraudengine.fraudruleengine.service.TransactionService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DltReprocessingControllerSecurityTest {

    private static final String REPLAY_ENDPOINT =
            "/api/admin/dlt/reprocess?partition=0&offset=10";

    @LocalServerPort
    private int port;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private DltReprocessingService dltReprocessingService;

    @MockitoBean
    private TransactionService transactionService;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void shouldAllowRuleAdminToRequestReplay() throws Exception {
        // Arrange
        String token = tokenFor("RULE_ADMIN");

        // Act
        var response = request(REPLAY_ENDPOINT, token);

        // Assert
        assertEquals(200, response.statusCode());
        verify(dltReprocessingService).reprocess(0, 10L);
    }

    @Test
    void shouldDenyRuleViewerAccessToReplay() throws Exception {
        // Arrange
        String token = tokenFor("RULE_VIEWER");

        // Act
        var response = request(REPLAY_ENDPOINT, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldDenyFraudAnalystAccessToReplay() throws Exception {
        // Arrange
        String token = tokenFor("FRAUD_ANALYST");

        // Act
        var response = request(REPLAY_ENDPOINT, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldDenyEvaluationViewerAccessToReplay() throws Exception {
        // Arrange
        String token = tokenFor("EVALUATION_VIEWER");

        // Act
        var response = request(REPLAY_ENDPOINT, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldDenyAuthenticatedUserWithoutRoles() throws Exception {
        // Arrange
        String token = tokenFor();

        // Act
        var response = request(REPLAY_ENDPOINT, token);

        // Assert
        assertEquals(403, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldRejectUnauthenticatedReplayRequest() throws Exception {
        // Act
        var response = request(REPLAY_ENDPOINT, null);

        // Assert
        assertEquals(401, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldRejectInvalidBearerToken() throws Exception {
        // Arrange
        when(jwtDecoder.decode("invalid-token"))
                .thenThrow(new BadJwtException("Invalid token"));

        // Act
        var response = request(REPLAY_ENDPOINT, "invalid-token");

        // Assert
        assertEquals(401, response.statusCode());
        verifyNoInteractions(dltReprocessingService);
    }

    @Test
    void shouldNotExposeDirectTransactionSubmission() throws Exception {
        // Arrange
        String token = tokenFor("RULE_ADMIN");

        // Act
        var response = request("/api/v1/transactions", token);

        // Assert
        assertEquals(404, response.statusCode());
        verifyNoInteractions(transactionService);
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

    private HttpResponse<String> request(String path, String token)
            throws Exception {

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.noBody());

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        return client.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }
}