package com.fraudengine.fraudruleengine.exception;

import com.fraudengine.fraudruleengine.controller.FraudConfigurationController;
import com.fraudengine.fraudruleengine.dto.TransactionRequestDto;
import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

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

    @Test
    void nonConfigurationValidationFailureShouldKeepExistingPlainTextResponse() throws Exception {
        // Arrange: the handler's return type changed to ResponseEntity<?>; other endpoints must be unaffected
        MethodArgumentNotValidException exception = validationException(new TransactionRequestDto(), "amount", "must not be null");

        // Act
        ResponseEntity<?> response = handler.handleValidationException(exception);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("Request validation failed", response.getBody());
    }

    @Test
    @SuppressWarnings("unchecked")
    void configurationValidationFailureShouldReturnFieldErrors() throws Exception {
        // Arrange
        MethodArgumentNotValidException exception = validationException(new UpdateFraudConfigurationDto(), "fraudThreshold", "must be greater than 0");
        exception.getBindingResult().addError(new FieldError("request", "fraudThreshold", "second message"));
        exception.getBindingResult().addError(new FieldError("request", "changeReason", "must not be blank"));

        // Act
        ResponseEntity<?> response = handler.handleValidationException(exception);

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertNotNull(body);
        assertEquals(400, body.get("status"));
        assertEquals("Bad Request", body.get("error"));
        assertEquals("Fraud configuration validation failed", body.get("message"));
        assertEquals(Map.of("fraudThreshold", "must be greater than 0", "changeReason", "must not be blank"), body.get("fieldErrors"));
        assertEquals(4, body.size(), "Response must not include stack traces or other details");
    }

    @Test
    void fraudConfigurationValidationExceptionShouldMapToBadRequest() {
        // Act
        ResponseEntity<Map<String, Object>> response = handler.handleFraudConfigurationValidationException(
                new FraudConfigurationValidationException("Fraud threshold must not exceed 9007199254740991"));

        // Assert
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Fraud threshold must not exceed 9007199254740991", response.getBody().get("message"));
        assertEquals(3, response.getBody().size());
    }

    @Test
    void fraudConfigurationVersionConflictShouldMapToConflict() {
        // Act
        ResponseEntity<Map<String, Object>> response = handler.handleFraudConfigurationVersionConflict(
                new FraudConfigurationVersionConflictException("Fraud configuration version conflict"));

        // Assert
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(409, response.getBody().get("status"));
        assertEquals("Conflict", response.getBody().get("error"));
        assertEquals("Fraud configuration version conflict", response.getBody().get("message"));
        assertEquals(3, response.getBody().size(), "Response must not include stack traces or other details");
    }

    private static MethodArgumentNotValidException validationException(Object target, String field, String message) throws Exception {
        MethodParameter parameter = new MethodParameter(FraudConfigurationController.class
                .getMethod("updateConfiguration", UpdateFraudConfigurationDto.class), 0);
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(target, "request");
        bindingResult.addError(new FieldError("request", field, message));
        return new MethodArgumentNotValidException(parameter, bindingResult);
    }
}
