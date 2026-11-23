package com.fraudengine.fraudruleengine.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.MethodArgumentNotValidException;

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

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleValidationException(
            MethodArgumentNotValidException exception) {

        exception.getBindingResult().getFieldErrors().forEach(fieldError -> {

            log.atWarn()
                    .addKeyValue("event", "TRANSACTION_VALIDATION_FAILED")
                    .addKeyValue("field", fieldError.getField())
                    .addKeyValue("reason", fieldError.getDefaultMessage())
                    .log("Request validation failed");

        });

        return ResponseEntity
                .status(HttpStatus.BAD_REQUEST)
                .body("Request validation failed");
    }
}
