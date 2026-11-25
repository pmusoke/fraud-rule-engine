package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.RuleType;
import com.fraudengine.fraudruleengine.snapshots.RuleSnapshot;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class RuleNodeEqualityTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldConsiderEquivalentConditionObjectsEqual() {
        // Arrange
        Condition first = new Condition("amount", "GT", 25000);
        Condition second = new Condition("amount", "GT", 25000);
        Condition third = new Condition("amount", "GT", 25000);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertNotSame(first, second);
        assertTrue(equal);
        assertEquals(second, first);
        assertEquals(second, third);
        assertEquals(first, third);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldRespectConditionEqualityContract() {
        // Arrange
        Condition original = new Condition("amount", "GT", 25000);

        // Act
        boolean equalToItself = original.equals(original);
        boolean equalToNull = original.equals(null);
        boolean equalToOtherType = original.equals("not a Condition");

        // Assert
        assertTrue(equalToItself);
        assertFalse(equalToNull);
        assertFalse(equalToOtherType);
    }

    @Test
    void shouldConsiderEquivalentConditionGroupObjectsEqual() {
        // Arrange
        ConditionGroup first = createNestedGroup();
        ConditionGroup second = createNestedGroup();
        ConditionGroup third = createNestedGroup();

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertNotSame(first, second);
        assertTrue(equal);
        assertEquals(second, first);
        assertEquals(second, third);
        assertEquals(first, third);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldRespectConditionGroupEqualityContract() {
        // Arrange
        ConditionGroup original = createNestedGroup();

        // Act
        boolean equalToItself = original.equals(original);
        boolean equalToNull = original.equals(null);
        boolean equalToOtherType = original.equals("not a ConditionGroup");

        // Assert
        assertTrue(equalToItself);
        assertFalse(equalToNull);
        assertFalse(equalToOtherType);
    }

    @Test
    void shouldConsiderEquivalentRuleSnapshotObjectsEqual() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();
        RuleSnapshot third = createSnapshot();

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertNotSame(first, second);
        assertTrue(equal);
        assertEquals(second, first);
        assertEquals(second, third);
        assertEquals(first, third);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldRespectRuleSnapshotEqualityContract() {
        // Arrange
        RuleSnapshot original = createSnapshot();

        // Act
        boolean equalToItself = original.equals(original);
        boolean equalToNull = original.equals(null);
        boolean equalToOtherType = original.equals("not a RuleSnapshot");

        // Assert
        assertTrue(equalToItself);
        assertFalse(equalToNull);
        assertFalse(equalToOtherType);
    }

    @Test
    void shouldDistinguishConditionsWithDifferentField() {
        // Arrange
        Condition first = new Condition("amount", "GT", 25000);
        Condition second = new Condition("country", "GT", 25000);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertFalse(equal);
        assertNotEquals(second, first);
    }

    @Test
    void shouldDistinguishConditionsWithDifferentOperator() {
        // Arrange
        Condition first = new Condition("amount", "GT", 25000);
        Condition second = new Condition("amount", "GTE", 25000);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertFalse(equal);
        assertNotEquals(second, first);
    }

    @Test
    void shouldDistinguishConditionsWithDifferentValue() {
        // Arrange
        Condition first = new Condition("amount", "GT", 25000);
        Condition second = new Condition("amount", "GT", 30000);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertFalse(equal);
        assertNotEquals(second, first);
    }

    @Test
    void shouldDistinguishConditionsWithDifferentNumericType() {
        // Arrange
        Condition first = new Condition("amount", "GT", 25000);
        Condition second = new Condition("amount", "GT", 25000.0);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertFalse(equal);
        assertNotEquals(second, first);
    }

    @Test
    void shouldHandleNullConditionValues() {
        // Arrange
        Condition first = new Condition("amount", "GT", null);
        Condition second = new Condition("amount", "GT", null);
        Condition third = new Condition("amount", "GT", 25000);

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertTrue(equal);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, third);
    }

    @Test
    void shouldDistinguishGroupsWithDifferentNestedValue() {
        // Arrange
        ConditionGroup first = createNestedGroup();
        ConditionGroup second = createNestedGroup();

        // Act
        ConditionGroup inner = (ConditionGroup) second.getChildren().get(1);
        ConditionGroup deepest = (ConditionGroup) inner.getChildren().get(1);
        Condition leaf = (Condition) deepest.getChildren().get(0);
        leaf.setValue("EUR");

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishGroupsWithDifferentNestedOperator() {
        // Arrange
        ConditionGroup first = createNestedGroup();
        ConditionGroup second = createNestedGroup();

        // Act
        ConditionGroup inner = (ConditionGroup) second.getChildren().get(1);
        inner.setOperator("AND");

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishGroupsWithDifferentChildOrder() {
        // Arrange
        ConditionGroup first = createNestedGroup();
        ConditionGroup second = createNestedGroup();

        // Act
        second.setChildren(List.of(second.getChildren().get(1),
                second.getChildren().get(0)));

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishGroupsWithDifferentChildCount() {
        // Arrange
        ConditionGroup first = createNestedGroup();
        ConditionGroup second = createNestedGroup();

        // Act
        second.setChildren(List.of(second.getChildren().get(0)));

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentId() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setId(2L);

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentName() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setName("Different name");

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentRuleType() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setRuleType(RuleType.HARD);

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentWeight() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setWeight(30);

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentActiveStatus() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setActive(false);

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldDistinguishSnapshotsWithDifferentConditions() {
        // Arrange
        RuleSnapshot first = createSnapshot();
        RuleSnapshot second = createSnapshot();

        // Act
        second.setConditions(new Condition("amount", "GT", 50000));

        // Assert
        assertNotEquals(first, second);
    }

    @Test
    void shouldHandleNullHardRuleWeights() {
        // Arrange
        RuleSnapshot first = new RuleSnapshot(1L, "Hard rule", RuleType.HARD,
                null, true, createNestedGroup());
        RuleSnapshot second = new RuleSnapshot(1L, "Hard rule", RuleType.HARD,
                null, true, createNestedGroup());

        // Act
        boolean equal = first.equals(second);

        // Assert
        assertTrue(equal);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldPreserveConditionEqualityAfterIntegerJsonRoundTrip() {
        // Arrange
        Condition original = new Condition("amount", "GT", 25000);

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleNode copy = objectMapper.readValue(json, RuleNode.class);

        // Assert
        assertNotSame(original, copy);
        Condition copiedCondition = assertInstanceOf(Condition.class, copy);
        assertInstanceOf(Integer.class, copiedCondition.getValue());
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    @Test
    void shouldPreserveConditionEqualityAfterLongJsonRoundTrip() {
        // Arrange
        Condition original = new Condition("amount", "GT", 3000000000L);

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleNode copy = objectMapper.readValue(json, RuleNode.class);

        // Assert
        assertNotSame(original, copy);
        Condition copiedCondition = assertInstanceOf(Condition.class, copy);
        assertInstanceOf(Long.class, copiedCondition.getValue());
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    @Test
    void shouldPreserveConditionEqualityAfterDoubleJsonRoundTrip() {
        // Arrange
        Condition original = new Condition("amount", "GT", 25000.75);

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleNode copy = objectMapper.readValue(json, RuleNode.class);

        // Assert
        assertNotSame(original, copy);
        Condition copiedCondition = assertInstanceOf(Condition.class, copy);
        assertInstanceOf(Double.class, copiedCondition.getValue());
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    @Test
    void shouldPreserveConditionEqualityAfterStringJsonRoundTrip() {
        // Arrange
        Condition original = new Condition("country", "EQ", "ZA");

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleNode copy = objectMapper.readValue(json, RuleNode.class);

        // Assert
        assertNotSame(original, copy);
        Condition copiedCondition = assertInstanceOf(Condition.class, copy);
        assertInstanceOf(String.class, copiedCondition.getValue());
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    @Test
    void shouldPreserveNestedGroupEqualityAfterJsonRoundTrip() {
        // Arrange
        ConditionGroup original = createNestedGroup();

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleNode copy = objectMapper.readValue(json, RuleNode.class);

        // Assert
        assertNotSame(original, copy);
        ConditionGroup copiedGroup = assertInstanceOf(ConditionGroup.class, copy);
        assertNotSame(original.getChildren().get(1), copiedGroup.getChildren().get(1));
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    @Test
    void shouldPreserveSnapshotEqualityAfterJsonRoundTrip() {
        // Arrange
        RuleSnapshot original = createSnapshot();

        // Act
        String json = objectMapper.writeValueAsString(original);
        RuleSnapshot copy = objectMapper.readValue(json, RuleSnapshot.class);

        // Assert
        assertNotSame(original, copy);
        assertNotSame(original.getConditions(), copy.getConditions());
        assertEquals(original, copy);
        assertEquals(original.hashCode(), copy.hashCode());
    }

    private ConditionGroup createNestedGroup() {
        Condition amount = new Condition("amount", "GT", 25000.75);
        Condition country = new Condition("country", "EQ", "ZA");
        Condition currency = new Condition("currency", "EQ", "USD");
        Condition transactionType = new Condition("transactionType", "EQ", "TRANSFER");

        ConditionGroup deepestGroup = new ConditionGroup("AND", List.of(currency, transactionType));
        ConditionGroup innerGroup = new ConditionGroup("OR", List.of(country, deepestGroup));
        return new ConditionGroup("AND", List.of(amount, innerGroup));
    }

    private RuleSnapshot createSnapshot() {
        return new RuleSnapshot(1L, "High value transaction", RuleType.SOFT,
                70, true, createNestedGroup());
    }
}
