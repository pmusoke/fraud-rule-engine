package com.fraudengine.fraudruleengine.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void ruleValidationExceptionShouldMapToBadRequestWithMessage() {
        // Arrange
        RuleValidationException exception = new RuleValidationException("Hard rule should not have a weight");

        // Act
        ResponseEntity<Map<String, Object>> response = handler.handleRuleValidationException(exception);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(400, response.getBody().get("status"));
        assertEquals("Bad Request", response.getBody().get("error"));
        assertEquals("Hard rule should not have a weight", response.getBody().get("message"));
        assertEquals(3, response.getBody().size(), "Response must not include stack traces or other details");
    }

    @Test
    void nullOrBlankMessageShouldFallBackToGenericMessage() {
        // Arrange / Act / Assert
        assertEquals(GlobalExceptionHandler.DEFAULT_RULE_VALIDATION_MESSAGE,
                GlobalExceptionHandler.toClientSafeMessage(null));
        assertEquals(GlobalExceptionHandler.DEFAULT_RULE_VALIDATION_MESSAGE,
                GlobalExceptionHandler.toClientSafeMessage("   "));
        assertEquals(GlobalExceptionHandler.DEFAULT_RULE_VALIDATION_MESSAGE,
                GlobalExceptionHandler.toClientSafeMessage("\n\t"));
    }

    @Test
    void controlCharactersShouldBeRemovedFromMessage() {
        // Arrange
        String message = "Value: abc\r\nINJECTED is invalid for field: amount";

        // Act
        String safe = GlobalExceptionHandler.toClientSafeMessage(message);

        // Assert
        assertFalse(safe.contains("\n"));
        assertFalse(safe.contains("\r"));
        assertTrue(safe.startsWith("Value: abc"));
    }

    @Test
    void longMessagesShouldBeTruncated() {
        // Arrange
        String message = "Value: " + "x".repeat(10_000) + " is invalid for field: customerId";

        // Act
        String safe = GlobalExceptionHandler.toClientSafeMessage(message);

        // Assert
        assertEquals(GlobalExceptionHandler.MAX_RULE_VALIDATION_MESSAGE_LENGTH + 3, safe.length());
        assertTrue(safe.endsWith("..."));
    }

    @Test
    void ruleValidationExceptionShouldRemainAnIllegalArgumentException() {
        // Existing callers and tests rely on validator failures being IllegalArgumentExceptions
        assertInstanceOf(IllegalArgumentException.class, new RuleValidationException("message"));
    }
}
