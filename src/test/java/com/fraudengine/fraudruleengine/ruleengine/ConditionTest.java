package com.fraudengine.fraudruleengine.ruleengine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ConditionTest {

    @Test
    void shouldCreateAndPopulateConditionUsingSetters() {

        // Arrange
        Condition condition = new Condition();

        // Act
        condition.setField("amount");
        condition.setOperator("GT");
        condition.setValue(25000);

        // Assert
        assertEquals("amount", condition.getField());
        assertEquals("GT", condition.getOperator());
        assertEquals(25000, condition.getValue());
    }
}
