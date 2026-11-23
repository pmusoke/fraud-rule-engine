package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.Category;
import com.fraudengine.fraudruleengine.enums.Country;
import com.fraudengine.fraudruleengine.enums.Currency;
import com.fraudengine.fraudruleengine.enums.DeviceType;
import com.fraudengine.fraudruleengine.enums.TransactionType;
import com.fraudengine.fraudruleengine.record.TransactionEvaluationInput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class RuleEvaluatorTest {

    private final RuleEvaluator ruleEvaluator = new RuleEvaluator();


    @Test
    void shouldReturnTrueWhenAllAndConditionsMatch() {

        // Create a transaction with an amount of R30,000
        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        // First condition: amount > 25000
        Condition conditionOne = new Condition("amount", "GT", 25000);

        // Second condition: amount < 50000
        Condition conditionTwo = new Condition("amount", "LT", 50000);

        // Combine both conditions using AND
        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(conditionOne, conditionTwo)
        );

        // Evaluate the transaction against the AND group
        boolean result = ruleEvaluator.evaluate(transaction, conditionGroup);

        // Both conditions are true, so the result should be true
        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenOneAndConditionDoesNotMatch() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition conditionOne = new Condition("amount", "GT", 25000);
        Condition conditionTwo = new Condition("amount", "GT", 50000);

        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(conditionOne, conditionTwo)
        );

        boolean result = ruleEvaluator.evaluate(transaction, conditionGroup);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenOneOrConditionMatches() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition conditionOne = new Condition("amount", "GT", 50000);
        Condition conditionTwo = new Condition("amount", "GT", 25000);

        ConditionGroup conditionGroup = new ConditionGroup(
                "OR",
                List.of(conditionOne, conditionTwo)
        );

        boolean result = ruleEvaluator.evaluate(transaction, conditionGroup);

        assertTrue(result);
    }



    @Test
    void shouldReturnFalseWhenNoOrConditionsMatch() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition conditionOne = new Condition("amount", "GT", 50000);
        Condition conditionTwo = new Condition("amount", "LT", 10000);

        ConditionGroup conditionGroup = new ConditionGroup(
                "OR",
                List.of(conditionOne, conditionTwo)
        );

        boolean result = ruleEvaluator.evaluate(transaction, conditionGroup);

        assertFalse(result);
    }


    @Test
    void shouldEvaluateNestedAndOrConditions() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition amountCondition = new Condition("amount", "GT", 25000);

        Condition highAmountCondition = new Condition("amount", "GT", 50000);
        Condition lowAmountCondition = new Condition("amount", "LT", 40000);

        // Inner OR group
        ConditionGroup orGroup = new ConditionGroup(
                "OR",
                List.of(highAmountCondition, lowAmountCondition)
        );

        // Outer AND group
        ConditionGroup andGroup = new ConditionGroup(
                "AND",
                List.of(amountCondition, orGroup)
        );

        boolean result = ruleEvaluator.evaluate(transaction, andGroup);

        assertTrue(result);
    }


    @Test
    void shouldEvaluateThreeLevelsOfNestedConditions() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        // Innermost AND group
        ConditionGroup innerAndGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "LT", 40000),
                        new Condition("amount", "GT", 10000)
                )
        );

        // Middle OR group
        ConditionGroup orGroup = new ConditionGroup(
                "OR",
                List.of(
                        new Condition("amount", "GT", 50000),
                        innerAndGroup
                )
        );

        // Outermost AND group
        ConditionGroup outerAndGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "GT", 25000),
                        orGroup
                )
        );

        boolean result = ruleEvaluator.evaluate(transaction, outerAndGroup);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenAmountEqualsGteThreshold() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition condition = new Condition("amount", "GTE", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenAmountEqualsConditionValue() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition condition = new Condition("amount", "EQ", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenAmountEqualsLteThreshold() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                null,
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition condition = new Condition("amount", "LTE", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenCustomerIdMatches() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition condition = new Condition(
                "customerId",
                "EQ",
                "CUSTOMER-001"
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenCustomerIdDoesNotMatch() {

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null, null
        );

        Condition condition = new Condition(
                "customerId",
                "NEQ",
                "CUSTOMER-002"
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }



    @Test
    void shouldReturnTrueWhenTransactionTypeMatches() {

        TransactionType type = TransactionType.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null,
                type,
                null, null, null, null,
                null, null, null, null
        );

        Condition condition = new Condition(
                "transactionType",
                "EQ",
                type.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTransactionTypeMatchesNeqCondition() {

        TransactionType type = TransactionType.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null,
                type,
                null, null, null, null,
                null, null, null, null
        );

        Condition condition = new Condition(
                "transactionType",
                "NEQ",
                type.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenDeviceTypeMatches() {

        DeviceType deviceType = DeviceType.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null,
                deviceType,
                null, null, null, null, null
        );

        Condition condition = new Condition(
                "deviceType",
                "EQ",
                deviceType.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenDeviceTypeMatchesNeqCondition() {

        DeviceType deviceType = DeviceType.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null,
                deviceType,
                null, null, null, null, null
        );

        Condition condition = new Condition(
                "deviceType",
                "NEQ",
                deviceType.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenCategoryMatches() {

        Category category = Category.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null,
                category
        );

        Condition condition = new Condition(
                "category",
                "EQ",
                category.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenCategoryMatchesNeqCondition() {

        Category category = Category.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null, null,
                null, null, null, null,
                category
        );

        Condition condition = new Condition(
                "category",
                "NEQ",
                category.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenCountryMatches() {

        Country country = Country.values()[0];

        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("30000"),
                null, null, null, null, null,
                null,
                country,
                null, null, null
        );

        Condition condition = new Condition(
                "country",
                "EQ",
                country.name()
        );

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    // ---------------------------------------------------------------------
    // Country EQ / NEQ
    // ---------------------------------------------------------------------

    @Test
    void shouldReturnFalseWhenCountryDoesNotMatch() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "EQ", "US");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenCountryDoesNotMatchNeqCondition() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "NEQ", "US");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenCountryMatchesNeqCondition() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "NEQ", "ZA");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldThrowWhenCountryConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "GT", "US");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: GT", exception.getMessage());
    }


    @Test
    void shouldThrowWhenCountryConditionValueIsNotAKnownCountry() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "EQ", "XX");

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );
    }


    // ---------------------------------------------------------------------
    // Currency EQ / NEQ
    // ---------------------------------------------------------------------

    @Test
    void shouldReturnTrueWhenCurrencyMatches() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        Condition condition = new Condition("currency", "EQ", "ZAR");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenCurrencyDoesNotMatch() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        Condition condition = new Condition("currency", "EQ", "USD");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenCurrencyDoesNotMatchNeqCondition() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        Condition condition = new Condition("currency", "NEQ", "USD");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenCurrencyMatchesNeqCondition() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        Condition condition = new Condition("currency", "NEQ", "ZAR");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldThrowWhenCurrencyConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        Condition condition = new Condition("currency", "LT", "USD");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: LT", exception.getMessage());
    }


    @Test
    void shouldThrowWhenCurrencyConditionValueIsEnumInsteadOfString() {

        TransactionEvaluationInput transaction = currencyInput(Currency.ZAR);

        // Only String condition values are converted to enums
        Condition condition = new Condition("currency", "EQ", Currency.ZAR);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: currency"));
    }


    // ---------------------------------------------------------------------
    // Timestamp comparisons
    // ---------------------------------------------------------------------

    private static final Instant TRANSACTION_TIME = Instant.parse("2026-11-23T10:00:00Z");


    @Test
    void shouldReturnTrueWhenTimestampIsAfterGtThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "GT", "2026-11-23T09:59:59Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampEqualsGtThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "GT", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenTimestampEqualsGteThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "GTE", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampIsBeforeGteThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "GTE", "2026-11-23T10:00:01Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenTimestampEqualsConditionValue() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "EQ", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnTrueWhenTimestampEqualsConditionValueExpressedWithOffset() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        // 12:00 at UTC+2 is the same instant as 10:00 UTC
        Condition condition = new Condition("timestamp", "EQ", "2026-11-23T12:00:00+02:00");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampDoesNotEqualConditionValue() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "EQ", "2026-11-23T10:00:01Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenTimestampIsBeforeLtThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "LT", "2026-11-23T10:00:01Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampEqualsLtThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "LT", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenTimestampEqualsLteThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "LTE", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampIsAfterLteThreshold() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "LTE", "2026-11-23T09:59:59Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldThrowWhenTimestampConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        Condition condition = new Condition("timestamp", "NEQ", "2026-11-23T10:00:00Z");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: NEQ", exception.getMessage());
    }


    @Test
    void shouldThrowWhenTimestampConditionValueIsInstantInsteadOfString() {

        TransactionEvaluationInput transaction = timestampInput(TRANSACTION_TIME);

        // Only ISO-8601 String condition values are parsed into Instants
        Condition condition = new Condition("timestamp", "EQ", TRANSACTION_TIME);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: timestamp"));
    }


    // ---------------------------------------------------------------------
    // Null transaction field values
    // ---------------------------------------------------------------------

    @Test
    void shouldReturnFalseWhenAmountIsNull() {

        TransactionEvaluationInput transaction = emptyInput();

        Condition condition = new Condition("amount", "GT", 0);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenCustomerIdIsNull() {

        TransactionEvaluationInput transaction = emptyInput();

        Condition condition = new Condition("customerId", "EQ", "CUSTOMER-001");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenTimestampIsNull() {

        TransactionEvaluationInput transaction = emptyInput();

        Condition condition = new Condition("timestamp", "LT", "2026-11-23T10:00:00Z");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenCountryIsNullForNeqCondition() {

        TransactionEvaluationInput transaction = emptyInput();

        // A missing value is treated as "no match" for every operator, including NEQ
        Condition condition = new Condition("country", "NEQ", "ZA");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenFieldIsNullBeforeValidatingOperator() {

        TransactionEvaluationInput transaction = emptyInput();

        // The null check happens before operator validation, so no exception is raised
        Condition condition = new Condition("currency", "BETWEEN", "ZAR");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenNullFieldIsOnlyMatchingCandidateInOrGroup() {

        TransactionEvaluationInput transaction = emptyInput();

        ConditionGroup conditionGroup = new ConditionGroup(
                "OR",
                List.of(
                        new Condition("deviceType", "EQ", "MOBILE"),
                        new Condition("category", "EQ", "ONLINE")
                )
        );

        boolean result = ruleEvaluator.evaluate(transaction, conditionGroup);

        assertFalse(result);
    }


    // ---------------------------------------------------------------------
    // Invalid comparison operators
    // ---------------------------------------------------------------------

    @Test
    void shouldThrowWhenAmountConditionUsesNeqOperator() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "NEQ", 30000);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: NEQ", exception.getMessage());
    }


    @Test
    void shouldThrowWhenAmountConditionUsesUnknownOperator() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "BETWEEN", 30000);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: BETWEEN", exception.getMessage());
    }


    @Test
    void shouldThrowWhenStringConditionUsesOrderingOperator() {

        TransactionEvaluationInput transaction = customerIdInput("CUSTOMER-001");

        Condition condition = new Condition("customerId", "GT", "CUSTOMER-000");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: GT", exception.getMessage());
    }


    @Test
    void shouldThrowWhenTransactionTypeConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = transactionTypeInput(TransactionType.TRANSFER);

        Condition condition = new Condition("transactionType", "GTE", "TRANSFER");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: GTE", exception.getMessage());
    }


    @Test
    void shouldThrowWhenDeviceTypeConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = deviceTypeInput(DeviceType.MOBILE);

        Condition condition = new Condition("deviceType", "LT", "MOBILE");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: LT", exception.getMessage());
    }


    @Test
    void shouldThrowWhenCategoryConditionUsesUnsupportedOperator() {

        TransactionEvaluationInput transaction = categoryInput(Category.ONLINE);

        Condition condition = new Condition("category", "LTE", "ONLINE");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Unsupported comparison operator: LTE", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Unsupported condition value types and fields
    // ---------------------------------------------------------------------

    @Test
    void shouldThrowWhenAmountConditionValueIsString() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "GT", "25000");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: amount"));
    }


    @Test
    void shouldThrowWhenConditionValueIsNull() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "GT", null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: amount"));
    }


    @Test
    void shouldThrowWhenStringConditionValueIsNumber() {

        TransactionEvaluationInput transaction = customerIdInput("CUSTOMER-001");

        Condition condition = new Condition("customerId", "EQ", 1);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: customerId"));
    }


    @Test
    void shouldThrowWhenEnumConditionValueIsNumber() {

        TransactionEvaluationInput transaction = deviceTypeInput(DeviceType.MOBILE);

        Condition condition = new Condition("deviceType", "EQ", 0);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: deviceType"));
    }


    @Test
    void shouldThrowWhenTransactionTypeConditionValueIsEnumInsteadOfString() {

        TransactionEvaluationInput transaction = transactionTypeInput(TransactionType.TRANSFER);

        Condition condition = new Condition("transactionType", "EQ", TransactionType.TRANSFER);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: transactionType"));
    }


    @Test
    void shouldThrowWhenCategoryConditionValueIsNumber() {

        TransactionEvaluationInput transaction = categoryInput(Category.ONLINE);

        Condition condition = new Condition("category", "EQ", 3);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: category"));
    }


    @Test
    void shouldThrowWhenCountryConditionValueIsEnumInsteadOfString() {

        TransactionEvaluationInput transaction = countryInput(Country.ZA);

        Condition condition = new Condition("country", "EQ", Country.ZA);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertTrue(exception.getMessage().startsWith("Unsupported condition value for field: country"));
    }


    @Test
    void shouldThrowWhenTransactionTypeConditionValueIsNotAKnownType() {

        TransactionEvaluationInput transaction = transactionTypeInput(TransactionType.TRANSFER);

        Condition condition = new Condition("transactionType", "EQ", "CRYPTO");

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );
    }


    @Test
    void shouldThrowWhenConditionFieldIsUnsupported() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("merchantName", "EQ", "SHOP");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("unsupported transaction field: merchantName", exception.getMessage());
    }


    @Test
    void shouldThrowWhenConditionFieldIsNull() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition(null, "EQ", 30000);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, condition)
        );

        assertEquals("Transaction field cannot be null.", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // Empty / null condition groups and unsupported rule nodes
    // ---------------------------------------------------------------------

    @Test
    void shouldThrowWhenConditionGroupHasNoChildren() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup("AND", new ArrayList<>());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );

        assertEquals("Condition group cannot be empty", exception.getMessage());
    }


    @Test
    void shouldThrowWhenConditionGroupChildrenAreNull() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup("OR", null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );

        assertEquals("Condition group cannot be empty", exception.getMessage());
    }


    @Test
    void shouldThrowWhenNestedConditionGroupIsEmpty() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "GT", 25000),
                        new ConditionGroup("OR", List.of())
                )
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );

        assertEquals("Condition group cannot be empty", exception.getMessage());
    }


    @Test
    void shouldThrowWhenConditionGroupOperatorIsUnsupported() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "XOR",
                List.of(new Condition("amount", "GT", 25000))
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );

        assertEquals("Unsupported rule node or condition value type", exception.getMessage());
    }


    @Test
    void shouldThrowWhenConditionGroupOperatorIsLowercase() {

        TransactionEvaluationInput transaction = amountInput("30000");

        // Group operators are matched case-sensitively
        ConditionGroup conditionGroup = new ConditionGroup(
                "and",
                List.of(new Condition("amount", "GT", 25000))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );
    }


    @Test
    void shouldThrowWhenConditionGroupOperatorIsNull() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                null,
                List.of(new Condition("amount", "GT", 25000))
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );

        assertEquals("Unsupported rule node or condition value type", exception.getMessage());
    }


    @Test
    void shouldThrowWhenRuleNodeTypeIsUnsupported() {

        TransactionEvaluationInput transaction = amountInput("30000");

        RuleNode unsupportedNode = new RuleNode() { };

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, unsupportedNode)
        );

        assertEquals("Unsupported rule node or condition value type", exception.getMessage());
    }


    @Test
    void shouldThrowWhenRuleNodeIsNull() {

        TransactionEvaluationInput transaction = amountInput("30000");

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, null)
        );

        assertEquals("Unsupported rule node or condition value type", exception.getMessage());
    }


    // ---------------------------------------------------------------------
    // AND / OR short-circuit behaviour
    //
    // An "exploding" condition throws whenever it is evaluated. If a group
    // returns without throwing, the exploding child was never evaluated.
    // ---------------------------------------------------------------------

    @Test
    void shouldStopEvaluatingAndGroupAfterFirstFalseCondition() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "GT", 50000),
                        explodingCondition()
                )
        );

        boolean result = assertDoesNotThrow(() -> ruleEvaluator.evaluate(transaction, conditionGroup));

        assertFalse(result);
    }


    @Test
    void shouldEvaluateNextAndConditionWhenPreviousConditionIsTrue() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "GT", 25000),
                        explodingCondition()
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );
    }


    @Test
    void shouldStopEvaluatingOrGroupAfterFirstTrueCondition() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "OR",
                List.of(
                        new Condition("amount", "GT", 25000),
                        explodingCondition()
                )
        );

        boolean result = assertDoesNotThrow(() -> ruleEvaluator.evaluate(transaction, conditionGroup));

        assertTrue(result);
    }


    @Test
    void shouldEvaluateNextOrConditionWhenPreviousConditionIsFalse() {

        TransactionEvaluationInput transaction = amountInput("30000");

        ConditionGroup conditionGroup = new ConditionGroup(
                "OR",
                List.of(
                        new Condition("amount", "GT", 50000),
                        explodingCondition()
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> ruleEvaluator.evaluate(transaction, conditionGroup)
        );
    }


    @Test
    void shouldNotEvaluateNestedGroupAfterAndShortCircuits() {

        TransactionEvaluationInput transaction = amountInput("30000");

        // The empty nested group would throw if it were ever evaluated
        ConditionGroup conditionGroup = new ConditionGroup(
                "AND",
                List.of(
                        new Condition("amount", "LT", 10000),
                        new ConditionGroup("OR", List.of())
                )
        );

        boolean result = assertDoesNotThrow(() -> ruleEvaluator.evaluate(transaction, conditionGroup));

        assertFalse(result);
    }


    // ---------------------------------------------------------------------
    // Missing true/false outcomes of comparison operators
    // ---------------------------------------------------------------------

    @Test
    void shouldReturnFalseWhenAmountEqualsGtThreshold() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "GT", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenAmountIsBelowGteThreshold() {

        TransactionEvaluationInput transaction = amountInput("29999.99");

        Condition condition = new Condition("amount", "GTE", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenAmountDoesNotEqualConditionValue() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "EQ", 30001);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenAmountEqualsConditionValueWithDifferentScale() {

        // compareTo ignores scale, so 30000.00 equals 30000
        TransactionEvaluationInput transaction = amountInput("30000.00");

        Condition condition = new Condition("amount", "EQ", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldCompareAmountAgainstDecimalConditionValue() {

        TransactionEvaluationInput transaction = amountInput("30000.50");

        Condition condition = new Condition("amount", "GT", 30000.49);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenAmountEqualsLtThreshold() {

        TransactionEvaluationInput transaction = amountInput("30000");

        Condition condition = new Condition("amount", "LT", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenAmountIsAboveLteThreshold() {

        TransactionEvaluationInput transaction = amountInput("30000.01");

        Condition condition = new Condition("amount", "LTE", 30000);

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenCustomerIdDoesNotMatch() {

        TransactionEvaluationInput transaction = customerIdInput("CUSTOMER-001");

        Condition condition = new Condition("customerId", "EQ", "CUSTOMER-002");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenCustomerIdMatchesNeqCondition() {

        TransactionEvaluationInput transaction = customerIdInput("CUSTOMER-001");

        Condition condition = new Condition("customerId", "NEQ", "CUSTOMER-001");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnFalseWhenTransactionTypeDoesNotMatch() {

        TransactionEvaluationInput transaction = transactionTypeInput(TransactionType.TRANSFER);

        Condition condition = new Condition("transactionType", "EQ", "WITHDRAWAL");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenTransactionTypeDoesNotMatchNeqCondition() {

        TransactionEvaluationInput transaction = transactionTypeInput(TransactionType.TRANSFER);

        Condition condition = new Condition("transactionType", "NEQ", "WITHDRAWAL");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenDeviceTypeDoesNotMatch() {

        TransactionEvaluationInput transaction = deviceTypeInput(DeviceType.MOBILE);

        Condition condition = new Condition("deviceType", "EQ", "ATM");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenDeviceTypeDoesNotMatchNeqCondition() {

        TransactionEvaluationInput transaction = deviceTypeInput(DeviceType.MOBILE);

        Condition condition = new Condition("deviceType", "NEQ", "ATM");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    @Test
    void shouldReturnFalseWhenCategoryDoesNotMatch() {

        TransactionEvaluationInput transaction = categoryInput(Category.ONLINE);

        Condition condition = new Condition("category", "EQ", "TRAVEL");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertFalse(result);
    }


    @Test
    void shouldReturnTrueWhenCategoryDoesNotMatchNeqCondition() {

        TransactionEvaluationInput transaction = categoryInput(Category.ONLINE);

        Condition condition = new Condition("category", "NEQ", "TRAVEL");

        boolean result = ruleEvaluator.evaluate(transaction, condition);

        assertTrue(result);
    }


    // ---------------------------------------------------------------------
    // Test helpers
    // ---------------------------------------------------------------------

    private static Condition explodingCondition() {
        // amount does not support NEQ, so evaluating this condition always throws
        return new Condition("amount", "NEQ", 0);
    }

    private static TransactionEvaluationInput emptyInput() {
        return new TransactionEvaluationInput(
                null, null, null, null, null, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput amountInput(String amount) {
        return new TransactionEvaluationInput(
                null, new BigDecimal(amount), null, null, null, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput customerIdInput(String customerId) {
        return new TransactionEvaluationInput(
                customerId, null, null, null, null, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput currencyInput(Currency currency) {
        return new TransactionEvaluationInput(
                null, null, currency, null, null, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput transactionTypeInput(TransactionType transactionType) {
        return new TransactionEvaluationInput(
                null, null, null, transactionType, null, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput timestampInput(Instant timestamp) {
        return new TransactionEvaluationInput(
                null, null, null, null, timestamp, null,
                null, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput deviceTypeInput(DeviceType deviceType) {
        return new TransactionEvaluationInput(
                null, null, null, null, null, null,
                deviceType, null, null, null, null, null
        );
    }

    private static TransactionEvaluationInput countryInput(Country country) {
        return new TransactionEvaluationInput(
                null, null, null, null, null, null,
                null, null, country, null, null, null
        );
    }

    private static TransactionEvaluationInput categoryInput(Category category) {
        return new TransactionEvaluationInput(
                null, null, null, null, null, null,
                null, null, null, null, null, category
        );
    }
}
