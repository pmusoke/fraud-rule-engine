package com.fraudengine.fraudruleengine.health;

import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class FraudRuleHealthIndicatorTest {

    private RuleRepository ruleRepository;
    private FraudRuleHealthIndicator fraudRuleHealthIndicator;

    @BeforeEach
    void setUp() {
        ruleRepository = mock(RuleRepository.class);

        fraudRuleHealthIndicator =
                new FraudRuleHealthIndicator(ruleRepository);
    }

    @Test
    void shouldReturnUpWhenActiveRulesAreSuccessfullyRetrieved() {

        // Arrange
        Rule rule = mock(Rule.class);

        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of(rule));

        // Act
        Health health = fraudRuleHealthIndicator.health();

        // Assert
        assertEquals(Status.UP, health.getStatus());

        verify(ruleRepository).findRulesByActive(true);
    }

    @Test
    void shouldReturnUpWhenNoActiveRulesExist() {

        // Arrange
        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of());

        // Act
        Health health = fraudRuleHealthIndicator.health();

        // Assert
        assertEquals(Status.UP, health.getStatus());

        verify(ruleRepository).findRulesByActive(true);
    }

    @Test
    void shouldReturnDownWhenRuleRetrievalFails() {

        // Arrange
        when(ruleRepository.findRulesByActive(true))
                .thenThrow(new DataAccessResourceFailureException(
                        "Database unavailable"));

        // Act
        Health health = fraudRuleHealthIndicator.health();

        // Assert
        assertEquals(Status.DOWN, health.getStatus());

        verify(ruleRepository).findRulesByActive(true);
    }
}
