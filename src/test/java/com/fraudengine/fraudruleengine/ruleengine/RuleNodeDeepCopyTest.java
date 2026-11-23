package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.models.Rule;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class RuleNodeDeepCopyTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldCreateIndependentCopyOfCondition() {

        // create the condition
        RuleNode condition = new Condition("amount", "GT", 25000);

        // serialize existing conditions into a JSON
        String json = objectMapper.writeValueAsString(condition);

        // deserialize the json into a new RuleNode object
        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        // assert that its not referring to the same object in memory
        assertNotSame(condition, copiedConditions);

        // verify that the copiedCondition is a Condition type
        assertInstanceOf(Condition.class, copiedConditions);

        Condition copiedCondition = (Condition) copiedConditions;

        // verify that the condition was indeed copied
        assertEquals("amount", copiedCondition.getField());
        assertEquals("GT", copiedCondition.getOperator());
        assertEquals(25000, ((Number) copiedCondition.getValue()).intValue());


    }

    @Test
    void shouldCreateIndependentCopyOfConditionGroup() {

        Condition amountCondition = new Condition("amount", "GT", 25000);
        Condition countryCondition = new Condition("country", "EQ", "ZA");
        List<RuleNode> children = new ArrayList<>();
        children.add(amountCondition);
        children.add(countryCondition);

        ConditionGroup conditionGroup = new ConditionGroup("AND", children);

        // serialize the condition tree
        String json = objectMapper.writeValueAsString(conditionGroup);

        // deserialize it into a new RuleNode
        RuleNode copiedConditions = objectMapper.readValue(json, RuleNode.class);

        // assert that the conditions aren't referring to the same object in memory
        assertNotSame(conditionGroup, copiedConditions);
        assertInstanceOf(ConditionGroup.class, copiedConditions);

        ConditionGroup copiedConditionGroup = (ConditionGroup) copiedConditions;

        // obtain the children
        List<RuleNode> originalChildren = conditionGroup.getChildren();
        List<RuleNode> copiedChildren = copiedConditionGroup.getChildren();

        assertNotSame(originalChildren.get(0), copiedChildren.get(0));
        assertNotSame(originalChildren.get(1), copiedChildren.get(1));

        assertEquals("AND", copiedConditionGroup.getOperator());
        assertEquals(2, copiedChildren.size());

        Condition copiedAmountCondition = (Condition) copiedChildren.get(0);
        assertEquals("amount", copiedAmountCondition.getField());
        assertEquals("GT", copiedAmountCondition.getOperator());
        assertEquals(25000, ((Number) copiedAmountCondition.getValue()).intValue());

        Condition copiedCountryCondition = (Condition) copiedChildren.get(1);
        assertEquals("country", copiedCountryCondition.getField());
        assertEquals("EQ", copiedCountryCondition.getOperator());
        assertEquals("ZA", copiedCountryCondition.getValue());



    }
}
