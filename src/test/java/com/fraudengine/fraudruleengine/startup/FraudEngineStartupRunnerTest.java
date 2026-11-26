package com.fraudengine.fraudruleengine.startup;

import com.fraudengine.fraudruleengine.models.Rule;
import com.fraudengine.fraudruleengine.repository.RuleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.boot.ApplicationArguments;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FraudEngineStartupRunnerTest {

    private RuleRepository ruleRepository;
    private KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;
    private MessageListenerContainer transactionListenerContainer;
    private MessageListenerContainer dltListenerContainer;
    private ApplicationArguments applicationArguments;
    private FraudEngineStartupRunner fraudEngineStartupRunner;

    @BeforeEach
    void setUp() {

        ruleRepository = mock(RuleRepository.class);

        kafkaListenerEndpointRegistry =
                mock(KafkaListenerEndpointRegistry.class);

        transactionListenerContainer =
                mock(MessageListenerContainer.class);

        dltListenerContainer =
                mock(MessageListenerContainer.class);

        applicationArguments = mock(ApplicationArguments.class);

        fraudEngineStartupRunner = new FraudEngineStartupRunner(
                ruleRepository,
                kafkaListenerEndpointRegistry,
                true);
    }

    @Test
    void shouldStartBothKafkaListenersWhenRulesAreSuccessfullyRetrieved() {

        // Arrange
        Rule rule = mock(Rule.class);

        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of(rule));

        when(kafkaListenerEndpointRegistry.getListenerContainers())
                .thenReturn(List.of(
                        transactionListenerContainer,
                        dltListenerContainer));

        // Act
        fraudEngineStartupRunner.run(applicationArguments);

        // Assert
        verify(ruleRepository).findRulesByActive(true);
        verify(transactionListenerContainer).start();
        verify(dltListenerContainer).start();
    }

    @Test
    void shouldStartKafkaListenersWhenNoActiveRulesExist() {

        // Arrange
        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of());

        when(kafkaListenerEndpointRegistry.getListenerContainers())
                .thenReturn(List.of(
                        transactionListenerContainer,
                        dltListenerContainer));

        // Act
        fraudEngineStartupRunner.run(applicationArguments);

        // Assert
        verify(ruleRepository).findRulesByActive(true);
        verify(transactionListenerContainer).start();
        verify(dltListenerContainer).start();
    }

    @Test
    void shouldPreventKafkaListenerStartupWhenRuleRetrievalFails() {

        // Arrange
        DataAccessResourceFailureException databaseException =
                new DataAccessResourceFailureException(
                        "Database unavailable");

        when(ruleRepository.findRulesByActive(true))
                .thenThrow(databaseException);

        // Act
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> fraudEngineStartupRunner.run(applicationArguments));

        // Assert
        assertEquals(
                "Unable to retrieve fraud rules during startup",
                exception.getMessage());

        assertSame(databaseException, exception.getCause());

        verify(ruleRepository).findRulesByActive(true);

        verifyNoInteractions(kafkaListenerEndpointRegistry);
        verifyNoInteractions(transactionListenerContainer);
        verifyNoInteractions(dltListenerContainer);
    }

    @Test
    void shouldNotStartKafkaListenersWhenAutoStartupIsDisabled() {

        // Arrange
        fraudEngineStartupRunner = new FraudEngineStartupRunner(
                ruleRepository,
                kafkaListenerEndpointRegistry,
                false);

        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of());

        // Act
        fraudEngineStartupRunner.run(applicationArguments);

        // Assert
        verify(ruleRepository).findRulesByActive(true);

        verifyNoInteractions(kafkaListenerEndpointRegistry);
        verifyNoInteractions(transactionListenerContainer);
        verifyNoInteractions(dltListenerContainer);
    }

    @Test
    void shouldRetrieveRulesBeforeStartingKafkaListeners() {

        // Arrange
        when(ruleRepository.findRulesByActive(true))
                .thenReturn(List.of());

        when(kafkaListenerEndpointRegistry.getListenerContainers())
                .thenReturn(List.of(
                        transactionListenerContainer,
                        dltListenerContainer));

        // Act
        fraudEngineStartupRunner.run(applicationArguments);

        // Assert
        InOrder inOrder = inOrder(
                ruleRepository,
                kafkaListenerEndpointRegistry,
                transactionListenerContainer,
                dltListenerContainer);

        inOrder.verify(ruleRepository).findRulesByActive(true);

        inOrder.verify(kafkaListenerEndpointRegistry)
                .getListenerContainers();

        inOrder.verify(transactionListenerContainer).start();
        inOrder.verify(dltListenerContainer).start();
    }
}
