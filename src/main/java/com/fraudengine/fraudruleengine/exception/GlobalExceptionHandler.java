package com.fraudengine.fraudruleengine.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.LinkedHashMap;
import java.util.Map;

import com.fraudengine.fraudruleengine.dto.UpdateFraudConfigurationDto;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(RuleVersionConflictException.class)
    public ResponseEntity<String> handleRuleVersionConflict(RuleVersionConflictException exception) {

        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<String> handleOptimisticLockingConflict(ObjectOptimisticLockingFailureException exception) {

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body("The rule was modified by another transaction. Please retrieve the latest version and try again.");
    }

    // Maximum length of a rule validation message returned to clients. Validator messages can echo the submitted
    // value, so the length is bounded to avoid reflecting arbitrarily large payloads back to the caller.
    static final int MAX_RULE_VALIDATION_MESSAGE_LENGTH = 300;

    static final String DEFAULT_RULE_VALIDATION_MESSAGE = "Rule validation failed";

    // Handles only RuleValidationException (not IllegalArgumentException in general) so that unrelated internal
    // errors are never translated into client-visible messages. RuleValidator messages describe the submitted rule
    // only (field, operator, value or structure) and contain no internal state.
    @ExceptionHandler(RuleValidationException.class)
    public ResponseEntity<Map<String, Object>> handleRuleValidationException(RuleValidationException exception) {

        String message = toClientSafeMessage(exception.getMessage());

        log.atWarn()
                .addKeyValue("event", "RULE_VALIDATION_FAILED")
                .log("Rule validation failed");

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        body.put("message", message);

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(body);
    }

    @ExceptionHandler(FraudConfigurationVersionConflictException.class)
    public ResponseEntity<Map<String, Object>> handleFraudConfigurationVersionConflict(
            FraudConfigurationVersionConflictException exception) {

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.CONFLICT.value());
        body.put("error", HttpStatus.CONFLICT.getReasonPhrase());
        body.put("message", exception.getMessage());

        return ResponseEntity
                .status(HttpStatus.CONFLICT)
                .body(body);
    }

    // Removes control characters and bounds the length of a validation message before it is returned to a client
    static String toClientSafeMessage(String message) {

        if (message == null || message.isBlank()) {
            return DEFAULT_RULE_VALIDATION_MESSAGE;
        }

        String sanitised = message.replaceAll("\\p{Cntrl}", " ").strip();

        if (sanitised.isEmpty()) {
            return DEFAULT_RULE_VALIDATION_MESSAGE;
        }

        if (sanitised.length() > MAX_RULE_VALIDATION_MESSAGE_LENGTH) {
            return sanitised.substring(0, MAX_RULE_VALIDATION_MESSAGE_LENGTH) + "...";
        }

        return sanitised;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<?> handleValidationException(
            MethodArgumentNotValidException exception) {

        if (exception.getBindingResult().getTarget()
                instanceof UpdateFraudConfigurationDto) {

            Map<String, String> fieldErrors = new LinkedHashMap<>();

            exception.getBindingResult().getFieldErrors()
                    .forEach(fieldError -> {

                        fieldErrors.putIfAbsent(
                                fieldError.getField(),
                                fieldError.getDefaultMessage()
                        );

                        log.atWarn()
                                .addKeyValue("event", "FRAUD_CONFIGURATION_VALIDATION_FAILED")
                                .addKeyValue("field", fieldError.getField())
                                .addKeyValue("reason", fieldError.getDefaultMessage())
                                .log("Fraud configuration validation failed");
                    });

            Map<String, Object> body = new LinkedHashMap<>();

            body.put("status", HttpStatus.BAD_REQUEST.value());
            body.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
            body.put("message", "Fraud configuration validation failed");
            body.put("fieldErrors", fieldErrors);

            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(body);
        }

        exception.getBindingResult().getFieldErrors().forEach(fieldError -> {

            log.atWarn()
                    .addKeyValue("event", "REQUEST_VALIDATION_FAILED")
                    .addKeyValue("field", fieldError.getField())
                    .addKeyValue("reason", fieldError.getDefaultMessage())
                    .log("Request validation failed");
        });

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body("Request validation failed");
    }

    @ExceptionHandler(FraudConfigurationValidationException.class)
    public ResponseEntity<Map<String, Object>>
    handleFraudConfigurationValidationException(
            FraudConfigurationValidationException exception) {

        log.atWarn()
                .addKeyValue("event", "FRAUD_CONFIGURATION_VALIDATION_FAILED")
                .log("Fraud configuration validation failed");

        Map<String, Object> body = new LinkedHashMap<>();

        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        body.put("message", exception.getMessage());

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body(body);
    }
}
