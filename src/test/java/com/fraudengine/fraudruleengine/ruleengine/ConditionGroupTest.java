package com.fraudengine.fraudruleengine.ruleengine;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConditionGroupTest {

    @Test
    void shouldCreateAndPopulateConditionGroupUsingSetters() {

        // Arrange
        ConditionGroup group = new ConditionGroup();

        Condition condition = new Condition(
                "amount",
                "GT",
                25000
        );

        List<RuleNode> children = List.of(condition);

        // Act
        group.setOperator("AND");
        group.setChildren(children);

        // Assert
        assertEquals("AND", group.getOperator());
        assertEquals(children, group.getChildren());
    }
}