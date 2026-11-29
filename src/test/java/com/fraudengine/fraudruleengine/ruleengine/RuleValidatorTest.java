package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.Category;
import com.fraudengine.fraudruleengine.enums.Country;
import com.fraudengine.fraudruleengine.enums.Currency;
import com.fraudengine.fraudruleengine.enums.DeviceType;
import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.enums.TransactionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class RuleValidatorTest {

    private final RuleValidator ruleValidator = new RuleValidator();

    @Test
    void validAmountConditionShouldPassValidation() {

        // create a valid condition
        Condition condition = new Condition("amount", "GT", 25000);

        // use assertDoesNotThrow()
        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));

    }

    @Test
    void invalidAmountOperatorShouldFailValidation() {

        // create an invalid condition
        Condition condition = new Condition("amount", "NEQ", 25000);

        // use assertThrows()
        assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition) );
    }

    @Test
    void invalidNestedConditionShouldFailValidation() {

        // construct the nested rule: Amount > 5000 AND (Country = UG OR currency > USD)
        Condition conditionOne = new Condition("currency", "GT", "USD");
        Condition conditionTwo = new Condition("country", "EQ", "UG");
        ArrayList<RuleNode> childrenOne = new ArrayList<>();
        childrenOne.add(conditionTwo);
        childrenOne.add(conditionOne);
        ConditionGroup conditionGroupOne = new ConditionGroup("OR", childrenOne);

        Condition conditionThree = new Condition("amount", "GT", 5000);
        ArrayList<RuleNode> childrenTwo = new ArrayList<>();
        childrenTwo.add(conditionThree);
        childrenTwo.add(conditionGroupOne);
        ConditionGroup conditionGroupTwo = new ConditionGroup("AND", childrenTwo);

        // assert that validation throws an exception
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroupTwo));

        assertTrue(exception.getMessage().contains("currency"));


    }

    @Test
    void validNestedConditionShouldPassValidation() {

        // construct the nested rule: Amount > 5000 AND (country = UG OR currency = USD)
        Condition conditionOne = new Condition("currency", "EQ", "USD");
        Condition conditionTwo = new Condition("country", "EQ", "UG");
        ArrayList<RuleNode> childrenOne = new ArrayList<>();
        childrenOne.add(conditionOne);
        childrenOne.add(conditionTwo);
        ConditionGroup conditionGroupOne = new ConditionGroup("OR", childrenOne);

        Condition conditionThree = new Condition("amount", "GT", 5000);
        ArrayList<RuleNode> childrenTwo = new ArrayList<>();
        childrenTwo.add(conditionThree);
        childrenTwo.add(conditionGroupOne);
        ConditionGroup conditionGroupTwo = new ConditionGroup("AND", childrenTwo);

        // use assertDoesNotThrow
        assertDoesNotThrow( () -> ruleValidator.validateRule(conditionGroupTwo));
    }

    @Test
    void invalidTimestampValueShouldFailValidation() {

        Condition condition = new Condition("timestamp", "GT", "BANANA");

        // use assert throws
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertTrue(exception.getMessage().contains("timestamp"));

    }

    @Test
    void invalidAmountValueShouldFailValidation() {

        // create an invalid condition
        Condition condition = new Condition("amount", "GT", "5000");

        // use assert throws
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertTrue(exception.getMessage().contains("amount"));
    }

    @Test
    void emptyConditionGroupShouldFailValidation() {

        // construct an AND group with an empty list
        ArrayList<RuleNode> children = new ArrayList<>();
        ConditionGroup conditionGroup = new ConditionGroup("AND", children);

        // use assert throws
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroup));

        assertEquals("Condition group cannot be empty or null", exception.getMessage());
    }

    @Test
    void nullConditionGroupChildrenShouldFailValidation() {

        // construct an AND group with null children
        ArrayList<RuleNode> children = null;
        ConditionGroup conditionGroup = new ConditionGroup("AND", children);

        // use assert throws
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroup));

        assertEquals("Condition group cannot be empty or null", exception.getMessage());
    }

    @Test
    void invalidConditionGroupOperatorShouldFailValidation() {

        // construct a condition Group with operator XOR
        Condition condition = new Condition("amount", "GT", 5000);

        ArrayList<RuleNode> children = new ArrayList<>();
        children.add(condition);

        ConditionGroup conditionGroup = new ConditionGroup("XOR", children);

        // use assert throws
        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroup));

        assertTrue(exception.getMessage().contains("XOR"));
    }

    @Test
    void shouldAcceptSoftRuleWithPositiveWeight() {

        assertDoesNotThrow( () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, 30));

    }

    @Test
    void shouldRejectSoftRuleWithNegativeWeight() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, -30));

        assertEquals("Weight must be positive for soft rule", exception.getMessage());
    }

    @Test
    void shouldRejectHardRuleWithWeight() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRuleMetadata(RuleType.HARD, 30));

        assertEquals("Hard rule should not have a weight", exception.getMessage());
    }

    @Test
    void shouldAcceptHardRuleWithoutWeight() {

        assertDoesNotThrow( () -> ruleValidator.validateRuleMetadata(RuleType.HARD, null));
    }

    @Test
    void shouldRejectSoftRuleWithNullWeight() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, null));

        assertEquals("Weight must be positive for soft rule", exception.getMessage());
    }

    @Test
    void shouldRejectSoftRuleWithZeroWeight() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRuleMetadata(RuleType.SOFT, 0));

        assertEquals("Weight must be positive for soft rule", exception.getMessage());
    }

    @Test
    void shouldRejectNullRuleType() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRuleMetadata(null, 30));

        assertEquals("Rule type cannot be null", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Null and unsupported rule nodes
    // ---------------------------------------------------------------------

    @Test
    void nullRuleNodeShouldFailValidation() {

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(null));

        assertEquals("Rule node cannot be null", exception.getMessage());
    }

    @Test
    void nullChildInConditionGroupShouldFailValidation() {

        // a group whose children list contains a null entry
        ArrayList<RuleNode> children = new ArrayList<>();
        children.add(new Condition("amount", "GT", 5000));
        children.add(null);
        ConditionGroup conditionGroup = new ConditionGroup("OR", children);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroup));

        assertEquals("Rule node cannot be null", exception.getMessage());
    }

    @Test
    void unsupportedRuleNodeTypeShouldFailValidation() {

        // a RuleNode implementation the validator does not know about
        class UnknownRuleNode implements RuleNode { }

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(new UnknownRuleNode()));

        assertEquals("Unsupported rule node type: UnknownRuleNode", exception.getMessage());
    }

    @Test
    void nullConditionGroupOperatorShouldFailValidation() {

        ConditionGroup conditionGroup = new ConditionGroup(null, List.of(new Condition("amount", "GT", 5000)));

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(conditionGroup));

        assertEquals("Unsupported operator: null", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Null and unsupported transaction fields
    // ---------------------------------------------------------------------

    @Test
    void nullFieldShouldFailValidation() {

        Condition condition = new Condition(null, "EQ", "CUST-001");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Transaction field cannot be null.", exception.getMessage());
    }

    @Test
    void unsupportedFieldShouldFailValidation() {

        Condition condition = new Condition("merchantName", "EQ", "SHOP");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("unsupported transaction field: merchantName", exception.getMessage());
    }

    // one valid condition for every supported transaction field
    static Stream<Arguments> validConditionForEverySupportedField() {
        return Stream.of(
                Arguments.of("customerId", "EQ", "CUST-001"),
                Arguments.of("amount", "GT", 25000),
                Arguments.of("currency", "EQ", Currency.ZAR.name()),
                Arguments.of("transactionType", "EQ", TransactionType.TRANSFER.name()),
                Arguments.of("timestamp", "GT", "2026-11-23T10:00:00Z"),
                Arguments.of("deviceId", "EQ", "DEVICE-001"),
                Arguments.of("deviceType", "NEQ", DeviceType.MOBILE.name()),
                Arguments.of("location", "EQ", "Johannesburg"),
                Arguments.of("country", "NEQ", Country.ZA.name()),
                Arguments.of("ipAddress", "EQ", "192.168.0.1"),
                Arguments.of("merchantId", "NEQ", "MERCHANT-001"),
                Arguments.of("category", "EQ", Category.ONLINE.name())
        );
    }

    @ParameterizedTest
    @MethodSource("validConditionForEverySupportedField")
    void validConditionForSupportedFieldShouldPassValidation(String field, String operator, Object value) {

        Condition condition = new Condition(field, operator, value);

        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));
    }


    // ---------------------------------------------------------------------
    // Comparison operators
    // ---------------------------------------------------------------------

    @Test
    void nullOperatorShouldFailValidation() {

        Condition condition = new Condition("amount", null, 5000);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Rule operator cannot be null.", exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GT", "GTE", "EQ", "LT", "LTE"})
    void everyOrderingOperatorShouldPassValidationForAmount(String operator) {

        Condition condition = new Condition("amount", operator, 5000);

        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GT", "GTE", "EQ", "LT", "LTE"})
    void everyOrderingOperatorShouldPassValidationForTimestamp(String operator) {

        Condition condition = new Condition("timestamp", operator, "2026-11-23T10:00:00Z");

        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));
    }

    @Test
    void neqOperatorOnTimestampShouldFailValidation() {

        Condition condition = new Condition("timestamp", "NEQ", "2026-11-23T10:00:00Z");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Unsupported Rule Operator: NEQ for field: timestamp", exception.getMessage());
    }

    @Test
    void orderingOperatorOnStringFieldShouldFailValidation() {

        Condition condition = new Condition("customerId", "GT", "CUST-001");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Unsupported Rule Operator: GT for field: customerId", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Null condition values and amount values
    // ---------------------------------------------------------------------

    @Test
    void nullValueShouldFailValidation() {

        Condition condition = new Condition("country", "EQ", null);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Rule value cannot be null", exception.getMessage());
    }

    @Test
    void decimalAmountValueShouldPassValidation() {

        // any Number subtype is accepted, not only Integer
        Condition condition = new Condition("amount", "GTE", new BigDecimal("2500.75"));

        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));
    }


    // ---------------------------------------------------------------------
    // Timestamp values
    // ---------------------------------------------------------------------

    @Test
    void timestampWithOffsetShouldPassValidation() {

        Condition condition = new Condition("timestamp", "LT", "2026-11-23T12:00:00+02:00");

        assertDoesNotThrow( () -> ruleValidator.validateRule(condition));
    }

    @Test
    void dateOnlyTimestampValueShouldFailValidation() {

        // an Instant needs a time and zone, so a bare date is rejected
        Condition condition = new Condition("timestamp", "GT", "2026-11-23");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Value: 2026-11-23 is invalid for field: timestamp", exception.getMessage());
    }

    @Test
    void instantTimestampValueShouldFailValidation() {

        // only ISO-8601 strings are accepted, not Instant objects
        Instant instant = Instant.parse("2026-11-23T10:00:00Z");
        Condition condition = new Condition("timestamp", "GT", instant);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Value: 2026-11-23T10:00:00Z is invalid for field: timestamp", exception.getMessage());
    }

    @Test
    void epochMillisTimestampValueShouldFailValidation() {

        Condition condition = new Condition("timestamp", "GT", 1795428000000L);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Value: 1795428000000 is invalid for field: timestamp", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // String field values
    // ---------------------------------------------------------------------

    @ParameterizedTest
    @ValueSource(strings = {"customerId", "deviceId", "location", "ipAddress", "merchantId"})
    void nonStringValueForStringFieldShouldFailValidation(String field) {

        Condition condition = new Condition(field, "EQ", 12345);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Value: 12345 is invalid for field: " + field, exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Enum field values: unknown constant names
    // ---------------------------------------------------------------------

    @Test
    void unknownCategoryShouldFailValidation() {

        Condition condition = new Condition("category", "EQ", "GAMBLING");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Category GAMBLING is not valid", exception.getMessage());
    }

    @Test
    void unknownDeviceTypeShouldFailValidation() {

        Condition condition = new Condition("deviceType", "EQ", "SMARTWATCH");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("deviceType SMARTWATCH is not valid", exception.getMessage());
    }

    @Test
    void unknownTransactionTypeShouldFailValidation() {

        Condition condition = new Condition("transactionType", "EQ", "CRYPTO");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("transactionType CRYPTO is not valid", exception.getMessage());
    }

    @Test
    void unknownCountryShouldFailValidation() {

        Condition condition = new Condition("country", "EQ", "XX");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Country XX is not valid", exception.getMessage());
    }

    @Test
    void lowercaseCountryShouldFailValidation() {

        // enum names are matched case-sensitively
        Condition condition = new Condition("country", "EQ", "za");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Country za is not valid", exception.getMessage());
    }

    @Test
    void unknownCurrencyShouldFailValidation() {

        Condition condition = new Condition("currency", "EQ", "XYZ");

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Currency XYZ is not valid", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Enum field values: wrong data type (enum constant instead of String)
    // ---------------------------------------------------------------------

    static Stream<Arguments> enumConstantInsteadOfStringValue() {
        return Stream.of(
                Arguments.of("category", Category.ONLINE),
                Arguments.of("deviceType", DeviceType.MOBILE),
                Arguments.of("transactionType", TransactionType.TRANSFER),
                Arguments.of("country", Country.ZA),
                Arguments.of("currency", Currency.ZAR)
        );
    }

    @ParameterizedTest
    @MethodSource("enumConstantInsteadOfStringValue")
    void enumConstantValueForEnumFieldShouldFailValidation(String field, Enum<?> value) {

        Condition condition = new Condition(field, "EQ", value);

        IllegalArgumentException exception = assertThrows( IllegalArgumentException.class, () -> ruleValidator.validateRule(condition));

        assertEquals("Value: " + value.name() + " is invalid for field: " + field, exception.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 99, 100})
    void shouldAcceptSoftRuleWeightWithinPermittedRange(int weight) {

        assertDoesNotThrow(
                () -> ruleValidator.validateRuleMetadata(
                        RuleType.SOFT, weight));
    }

    @ParameterizedTest
    @ValueSource(ints = {101, 1000, Integer.MAX_VALUE})
    void shouldRejectSoftRuleWeightAboveMaximum(int weight) {

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleValidator.validateRuleMetadata(
                        RuleType.SOFT, weight));

        assertEquals(
                "Weight must not exceed 100 for soft rule",
                exception.getMessage());
    }
}
