package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.config.KafkaConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.kafka.support.SendResult;

import java.nio.charset.StandardCharsets;
import java.sql.SQLTransientConnectionException;
import java.util.concurrent.CompletableFuture;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class KafkaConsumerConfigTest {

    @Test
    void shouldPreserveReplayAttemptIdWhenPublishingToDlt() {

        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);

        KafkaConsumerConfig consumerConfig = new KafkaConsumerConfig();

        DeadLetterPublishingRecoverer recoverer = consumerConfig.deadLetterPublishingRecoverer(kafkaTemplate);

        ConsumerRecord<String, String> failedRecord = new ConsumerRecord<>("fraud-transactions", 0, 10L, "TXT-TEST-001", "{\"transactionId\":\"TXN-TEST-001\"}" );

        failedRecord.headers().add("replay-attempt-id", "attempt-001".getBytes(StandardCharsets.UTF_8));

        SQLTransientConnectionException databaseException = new SQLTransientConnectionException("Simulated database connection failure");

        CompletableFuture<SendResult<String, String>> successfulFuture = CompletableFuture.completedFuture(null);

        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(successfulFuture);

        ListenerExecutionFailedException listenerException = new ListenerExecutionFailedException("Transaction processing failed", databaseException);

        recoverer.accept(failedRecord, null, listenerException);

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);

        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, String> publishedRecord = captor.getValue();

        assertEquals("fraud-transactions.DLT", publishedRecord.topic());
        assertNotNull(publishedRecord.headers().lastHeader("replay-attempt-id"));

        String replayAttemptId = new String(publishedRecord.headers().lastHeader("replay-attempt-id").value(), StandardCharsets.UTF_8);

        assertEquals("attempt-001", replayAttemptId);

        assertNotNull(publishedRecord.headers().lastHeader("failure-reason"));

        String failureReason = new String(publishedRecord.headers().lastHeader("failure-reason").value(), StandardCharsets.UTF_8);

        assertEquals("DATABASE_UNAVAILABLE", failureReason);

    }

    @Test
    void shouldClassifyRuleEvaluationFailureWhenPublishingToDlt() {

        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);

        KafkaConsumerConfig consumerConfig = new KafkaConsumerConfig();

        DeadLetterPublishingRecoverer recoverer =
                consumerConfig.deadLetterPublishingRecoverer(kafkaTemplate);

        ConsumerRecord<String, String> failedRecord = new ConsumerRecord<>(
                "fraud-transactions",
                0,
                11L,
                "TXN-TEST-002",
                "{\"transactionId\":\"TXN-TEST-002\"}"
        );

        RuleEvaluationException ruleException = new RuleEvaluationException(
                "Failed to evaluate rule: High Value Transaction",
                new IllegalStateException("Simulated rule failure")
        );

        ListenerExecutionFailedException listenerException =
                new ListenerExecutionFailedException(
                        "Transaction processing failed",
                        ruleException
                );

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        recoverer.accept(failedRecord, null, listenerException);

        ArgumentCaptor<ProducerRecord<String, String>> captor =
                ArgumentCaptor.forClass(ProducerRecord.class);

        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, String> publishedRecord = captor.getValue();

        assertEquals("fraud-transactions.DLT", publishedRecord.topic());

        assertNotNull(publishedRecord.headers().lastHeader("failure-reason"));

        String failureReason = new String(
                publishedRecord.headers().lastHeader("failure-reason").value(),
                StandardCharsets.UTF_8
        );

        assertEquals("RULE_EVALUATION_FAILED", failureReason);
    }

}
