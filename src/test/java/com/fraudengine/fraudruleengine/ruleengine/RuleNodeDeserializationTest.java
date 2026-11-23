package com.fraudengine.fraudruleengine.ruleengine;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;

public class RuleNodeDeserializationTest {

    @Test
    void conditionJsonShouldDeserializeToCondition() throws Exception {

        // create an object mapper
        ObjectMapper objectMapper = new ObjectMapper();

        // create a json string respresenting a Condition

        String jsonString = """
                {
                    "type": "CONDITION",
                    "field": "amount",
                    "operator": "GT",
                    "value": 25000
                }
                """;

        // Deserialise the Json into a RuleNode
        RuleNode ruleNode = objectMapper.readValue(jsonString, RuleNode.class);

        // Assert that the result is a condition
        assertInstanceOf(Condition.class, ruleNode);

        Condition condition = (Condition) ruleNode;
        assertEquals("amount", condition.getField());
        assertEquals("GT", condition.getOperator());
        assertEquals(25000, condition.getValue());
    }

    @Test
    void conditionGroupJsonDeserializeToConditionGroup() throws Exception {

        // create an object mapper
        ObjectMapper objectMapper = new ObjectMapper();

        // create a json string respresenting a ConditionGroup
        String jsonString = """
                {
                    "type": "GROUP",
                    "operator": "AND",
                    "children": [
                    {
                        "type": "CONDITION",
                        "field": "amount",
                        "operator": "GT",
                        "value": 25000
                    },
                    {
                        "type": "GROUP",
                        "operator": "OR",
                        "children": [
                            {
                                "type": "CONDITION",
                                "field": "country",
                                "operator": "EQ",
                                "value": "UG"
                            }
                        ]
                    }
                    ]
                }
                """;

        // Deserialise the Json into a RuleNode
        RuleNode ruleNode = objectMapper.readValue(jsonString, RuleNode.class);

        // Assert that the result is a conditionGroup
        assertInstanceOf(ConditionGroup.class, ruleNode);

        ConditionGroup conditionGroup = (ConditionGroup) ruleNode;

        assertEquals("AND", conditionGroup.getOperator());
        assertEquals(2, conditionGroup.getChildren().size());

        // assert that the first child is a condition
        RuleNode firstChild = conditionGroup.getChildren().get(0);

        assertInstanceOf(Condition.class, firstChild);

        // assert that the second child is a conditionGroup
        RuleNode secondChild = conditionGroup.getChildren().get(1);

        assertInstanceOf(ConditionGroup.class, secondChild);

        ConditionGroup secondChildConditionGroup = (ConditionGroup) secondChild;

        assertEquals("OR", secondChildConditionGroup.getOperator());

        assertEquals(1, secondChildConditionGroup.getChildren().size());

        // assert that the child of the conditioGroup is a condition
        RuleNode thirdChild = secondChildConditionGroup.getChildren().get(0);

        assertInstanceOf(Condition.class, thirdChild);

        Condition thirdChildCondition = (Condition) thirdChild;

        assertEquals("country", thirdChildCondition.getField());
        assertEquals("EQ", thirdChildCondition.getOperator());
        assertEquals("UG", thirdChildCondition.getValue());


    }

}
