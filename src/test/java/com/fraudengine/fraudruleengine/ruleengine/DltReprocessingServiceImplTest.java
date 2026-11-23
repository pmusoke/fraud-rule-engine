package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.repository.DltReplayRequestRepository;
import com.fraudengine.fraudruleengine.service.impl.DltReprocessingServiceImpl;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.junit.jupiter.api.Test;
import org.apache.kafka.clients.producer.ProducerRecord;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.kafka.clients.consumer.Consumer;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
public class DltReprocessingServiceImplTest {

    @MockitoBean
    private KafkaTemplate<String, String> kafkaTemplate;

    @MockitoBean
    private ConsumerFactory<String, String> consumerFactory;


    private Consumer<String, String> consumer;

    @Autowired
    private DltReprocessingServiceImpl dltReprocessingService;

    @Autowired
    private DltReplayRequestRepository dltReplayRequestRepository;

    @BeforeEach
    void setUp() {

        dltReplayRequestRepository.findByTransactionId("TXN-TEST-001").ifPresent(dltReplayRequestRepository::delete);

        consumer = mock(Consumer.class);


        when(consumerFactory.createConsumer(eq("fraud-dlt-admin"), isNull(), isNull(), any(Properties.class))).thenReturn(consumer);

        ConsumerRecord<String, String> consumerRecord = new ConsumerRecord<>("fraud-transactions.DLT", 0, 14L, "TXN-TEST-001", "{\"transactionId\":\"TXN-TEST-001\"}");

        consumerRecord.headers().add("failure-reason", "DATABASE_UNAVAILABLE".getBytes(StandardCharsets.UTF_8));

        TopicPartition topicPartition = new TopicPartition("fraud-transactions.DLT", 0);

        ConsumerRecords<String, String> consumerRecords = new ConsumerRecords<>(Map.of(topicPartition, List.of(consumerRecord)));

        when(consumer.poll(any(Duration.class))).thenReturn(consumerRecords);

    }

    @Test
    void shouldKeepReplayClaimsAsClaimedWhenKafkaPublicationFails() {

        CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();

        failedFuture.completeExceptionally(new RuntimeException("Simulated Kafka publication failure"));

        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(failedFuture);

        IllegalStateException exception = assertThrows(IllegalStateException.class, () -> dltReprocessingService.reprocess(0, 14L));

        assertEquals("Kafka replay publication was not confirmed", exception.getMessage());

        DltReplayRequest claim = dltReplayRequestRepository.findByTransactionId("TXN-TEST-001").orElseThrow();

        assertEquals(ReplayStatus.CLAIMED, claim.getReplayStatus());

        assertNotNull(claim.getReplayAttemptId());
    }

    @Test
    void shouldPublishReplayWithMatchingAttemptId() throws Exception {

        SendResult<String, String> sendResult = mock(SendResult.class);

        RecordMetadata recordMetadata = mock(RecordMetadata.class);

        when(sendResult.getRecordMetadata()).thenReturn(recordMetadata);

        CompletableFuture<SendResult<String, String>> successfulFuture = CompletableFuture.completedFuture(sendResult);

        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(successfulFuture);

        dltReprocessingService.reprocess(0, 14L);

        DltReplayRequest claim = dltReplayRequestRepository.findByTransactionId("TXN-TEST-001").orElseThrow();

        ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);

        verify(kafkaTemplate).send(captor.capture());

        ProducerRecord<String, String> publishedRecord = captor.getValue();

        assertNotNull(publishedRecord.headers().lastHeader("replay-attempt-id"));

        String kafkaAttemptId = new String(publishedRecord.headers().lastHeader("replay-attempt-id").value(), StandardCharsets.UTF_8);

        assertNotNull(claim.getReplayAttemptId());

        assertEquals(claim.getReplayAttemptId(), kafkaAttemptId);

        assertEquals(ReplayStatus.PUBLISHED, claim.getReplayStatus());
    }

    @AfterEach
    void tearDown() {
        dltReplayRequestRepository.findByTransactionId("TXN-TEST-001").ifPresent(dltReplayRequestRepository::delete);
    }
}
