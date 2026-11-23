package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.RuleType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;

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


}
