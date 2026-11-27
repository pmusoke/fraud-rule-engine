package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.exception.RuleValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies that every rule validation failure is reported as a {@link RuleValidationException}, so that the API layer
 * can translate it into an HTTP 400 response.
 */
class RuleValidatorExceptionTypeTest {

    private final RuleValidator ruleValidator = new RuleValidator();

    static Stream<Arguments> invalidRuleNodes() {
        return Stream.of(
                Arguments.of("null node", null, "Rule node cannot be null"),
                Arguments.of("unsupported group operator",
                        new ConditionGroup("XOR", List.of(new Condition("amount", "GT", 1))),
                        "Unsupported operator: XOR"),
                Arguments.of("empty group", new ConditionGroup("AND", List.of()),
                        "Condition group cannot be empty or null"),
                Arguments.of("null children", new ConditionGroup("OR", null),
                        "Condition group cannot be empty or null"),
                Arguments.of("empty nested group",
                        new ConditionGroup("AND", List.of(new ConditionGroup("OR", List.of()))),
                        "Condition group cannot be empty or null"),
                Arguments.of("null field", new Condition(null, "EQ", "x"), "Transaction field cannot be null."),
                Arguments.of("unknown field", new Condition("balance", "EQ", "x"),
                        "unsupported transaction field: balance"),
                Arguments.of("null operator", new Condition("amount", null, 1), "Rule operator cannot be null."),
                Arguments.of("comparison operator on string field", new Condition("country", "GT", "UG"),
                        "Unsupported Rule Operator: GT for field: country"),
                Arguments.of("null value", new Condition("amount", "GT", null), "Rule value cannot be null"),
                Arguments.of("string amount", new Condition("amount", "GT", "1000"),
                        "Value: 1000 is invalid for field: amount"),
                Arguments.of("invalid timestamp", new Condition("timestamp", "GT", "yesterday"),
                        "Value: yesterday is invalid for field: timestamp"),
                Arguments.of("invalid country", new Condition("country", "EQ", "XX"), "Country XX is not valid"),
                Arguments.of("invalid currency", new Condition("currency", "EQ", "ABC"), "Currency ABC is not valid"),
                Arguments.of("invalid category", new Condition("category", "EQ", "GAMBLING"),
                        "Category GAMBLING is not valid"),
                Arguments.of("invalid device type", new Condition("deviceType", "EQ", "WATCH"),
                        "deviceType WATCH is not valid"),
                Arguments.of("invalid transaction type", new Condition("transactionType", "EQ", "LOAN"),
                        "transactionType LOAN is not valid"),
                Arguments.of("non-string enum value", new Condition("currency", "EQ", 1),
                        "Value: 1 is invalid for field: currency")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidRuleNodes")
    void invalidRuleNodesShouldThrowRuleValidationException(String description, RuleNode node, String message) {
        // Act
        RuleValidationException exception = assertThrows(RuleValidationException.class,
                () -> ruleValidator.validateRule(node));

        // Assert
        assertEquals(message, exception.getMessage());
    }

    @Test
    void hardRuleWithWeightShouldThrowRuleValidationException() {
        RuleValidationException exception = assertThrows(RuleValidationException.class,
                () -> ruleValidator.validateRuleMetadata(RuleType.HARD, 10));

        assertEquals("Hard rule should not have a weight", exception.getMessage());
    }

    @Test
    void softRuleWithoutPositiveWeightShouldThrowRuleValidationException() {
        assertThrows(RuleValidationException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, null));
        assertThrows(RuleValidationException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, 0));
        assertThrows(RuleValidationException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, -5));
    }

    @Test
    void nullRuleTypeShouldThrowRuleValidationException() {
        assertThrows(RuleValidationException.class, () -> ruleValidator.validateRuleMetadata(null, null));
    }

    @Test
    void validMetadataShouldNotThrow() {
        assertDoesNotThrow(() -> ruleValidator.validateRuleMetadata(RuleType.HARD, null));
        assertDoesNotThrow(() -> ruleValidator.validateRuleMetadata(RuleType.SOFT, 40));
    }
}
