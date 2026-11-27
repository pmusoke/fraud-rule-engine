package com.fraudengine.fraudruleengine.exception;

/**
 * Thrown by {@link com.fraudengine.fraudruleengine.ruleengine.RuleValidator} when a proposed rule's metadata or
 * condition tree is invalid.
 *
 * <p>Extends {@link IllegalArgumentException} so existing callers and tests that expect an
 * IllegalArgumentException keep working, while allowing the API layer to translate rule validation failures
 * (and only those) into HTTP 400 responses with a client-safe message.</p>
 */
public class RuleValidationException extends IllegalArgumentException {

    public RuleValidationException(String message) {
        super(message);
    }
}
