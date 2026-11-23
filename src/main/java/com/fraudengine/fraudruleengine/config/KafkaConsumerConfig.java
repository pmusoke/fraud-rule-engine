package com.fraudengine.fraudruleengine.config;

import com.fraudengine.fraudruleengine.exception.RuleEvaluationException;
import com.fraudengine.fraudruleengine.exception.TransactionConflictException;
import com.fraudengine.fraudruleengine.exception.TransactionValidationException;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


import java.nio.charset.StandardCharsets;
import java.sql.SQLTransientConnectionException;
import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import org.apache.kafka.common.TopicPartition;
import tools.jackson.core.JacksonException;
import org.springframework.beans.factory.annotation.Qualifier;

@Configuration
public class KafkaConsumerConfig {


    // address of the kafka broker
    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    // which team the collection of collection workers belong to
    @Value("${spring.kafka.consumer.group-id}")
    private String groupId;

    // the supervisor tells the workers to collect parcels automatically
    @Value("${spring.kafka.listener.auto-startup:true}")
    private boolean kafkaListenerAutoStartup;

    @Bean
    public Map<String, Object> consumerConfig() {

        // creation of the instruction manual
        Map<String, Object> props = new HashMap<>();
        // address of kafka broker
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);

        // setting the name for the collection of collection works
        props.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
        // Instructions on how to decode the parcels label. how to deserialise from bytes to string
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        // Instructions on how to decode the parcels contents. how to deserialise from bytes to string
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        return props;

    }

    @Bean
    public ConsumerFactory<String, String> consumerFactory() {
        // creation of the Consumer Factory Object, which can create Kafka consumers. warehouse analogy, this creates the factory which producers collection workers, using the instruction manual
        return new DefaultKafkaConsumerFactory<>(consumerConfig());
    }

    @Bean
    public DeadLetterPublishingRecoverer deadLetterPublishingRecoverer(KafkaTemplate<String, String> kafkaTemplate) {

        // creation of object which forwards failed kafka records. record is the kafka record which failed processing,
        // and exception is the exception associated with that failure
        // the failed record is sent to fraud-transactions.DLT, along with the partition where it failed, eg if it
        // failed in partition 0 in fraud-transactions, it will be in
        // partition 0 of fraud-transactions.DLT.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate, (record, exception) -> new TopicPartition("fraud-transactions.DLT", record.partition()));

        // a kafka record has 3 pieces of information, the key(parcel label), the value(parcel contents) and the Header.
        // Header provides additional information about the parcel.
        recoverer.setHeadersFunction((record, exception) -> {

            // creation of an empty header
            RecordHeaders headers = new RecordHeaders();

            // creation of failureReason, setting it to a default UNKNOWN
            String failureReason = "UNKNOWN";

            // classify the failure be checking the exception and its underlying cause
            if (hasCause(exception, TransactionConflictException.class)) {
                failureReason = "TRANSACTION_CONFLICT";
            } else if (hasCause(exception,TransactionValidationException.class)) {
                failureReason = "INVALID_TRANSACTION";
            } else if (hasCause(exception, JacksonException.class)) {
                failureReason = "INVALID_JSON";
            } else if (hasCause(exception, SQLTransientConnectionException.class)) {
                failureReason = "DATABASE_UNAVAILABLE";
            } else if (hasCause(exception, RuleEvaluationException.class)) {
                failureReason = "RULE_EVALUATION_FAILED";
            }

            // adding to the empty header, why the transaction failed, and converting that reason into bytes
            // kafka headers store bytes
            headers.add("failure-reason", failureReason.getBytes(StandardCharsets.UTF_8));

            // returning the header to the recoverer
            return headers;

        });

        return recoverer;

    }

    @Bean
    public DeadLetterPublishingRecoverer invalidDltRecoverer(KafkaTemplate<String, String> kafkaTemplate) {

        // creation of object which forwards failed kafka records. record is the kafka record which failed processing,
        // and exception is the exception associated with that failure
        // the failed record is sent to fraud-transactions.DLT.INVALID, along with the partition where it failed, eg if it
        // failed in partition 0 in fraud-transactions, it will be in
        // partition 0 of fraud-transactions.DLT.Invalid
        // this is essentially moving transactions from DLT to DLT.invalid to prevent re-attempts to process them
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate, (record, exception) -> new TopicPartition("fraud-transactions.DLT.INVALID", record.partition()));

        // failed kafka publications are treated as error
        recoverer.setFailIfSendResultIsError(true);

        return recoverer;
    }

    private boolean hasCause(Throwable exception, Class<?> exceptionType) {

        Throwable current = exception;

        while (current != null) {

            if (exceptionType.isInstance(current)) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }

    @Bean
    public DefaultErrorHandler errorHandler(@Qualifier("deadLetterPublishingRecoverer") DeadLetterPublishingRecoverer recoverer) {

        // wait 1000 milliseconds between retries; allow 3 retries after initial failed attempt
        FixedBackOff fixedBackOff = new FixedBackOff(1000L, 3L);

        // create an error handler with a retry policy and a recoverer that publishes records to the DLT when recovery is needed
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, fixedBackOff);

        // if its a transaction conflict exception or invalid json dont retry processing
        errorHandler.addNotRetryableExceptions(TransactionConflictException.class, JacksonException.class, TransactionValidationException.class);

        return errorHandler;
    }

    @Bean
    public DefaultErrorHandler dltErrorHandler(@Qualifier("invalidDltRecoverer") DeadLetterPublishingRecoverer invalidDltRecoverer) {

        // wait 5000 milliseconds between retries; allow unlimited retries after initial failed attempt
        DefaultErrorHandler handler = new DefaultErrorHandler(invalidDltRecoverer, new FixedBackOff(5000L, FixedBackOff.UNLIMITED_ATTEMPTS));

        // illegal argument exceptions should not be retried. forward these records to the DLT.INVALID topic
        handler.addNotRetryableExceptions(IllegalArgumentException.class);

        return handler;
    }

    @Bean
    public KafkaListenerContainerFactory<ConcurrentMessageListenerContainer<String, String>> factory(ConsumerFactory<String, String> consumerFactory,@Qualifier("errorHandler") DefaultErrorHandler defaultErrorHandler) {

        // creation of factory that produces supervisors/kafka listener containers. responsible for managing the kafka consumers / collection workers
        ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();
        // which collection worker factory to use to produce collection workers.
        factory.setConsumerFactory(consumerFactory);
        // which error-handling instructions the supervisors should use
        factory.setCommonErrorHandler(defaultErrorHandler);

        // if the superviosor/listener container should start automatically
        factory.setAutoStartup(kafkaListenerAutoStartup);
        return factory;
    }

    @Bean
    public KafkaListenerContainerFactory<ConcurrentMessageListenerContainer<String, String>> dltFactory(ConsumerFactory<String, String> consumerFactory, @Qualifier("dltErrorHandler") DefaultErrorHandler dltErrorHandler) {

        // creation of factory that produces supervisors/kafka listener containers. responsible for managing the kafka consumers / collection workers
        ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();

        // which collection worker factory to use to produce collection workers.
        factory.setConsumerFactory(consumerFactory);
        // which error-handling instructions the supervisors should use
        factory.setCommonErrorHandler(dltErrorHandler);

        // if the superviosor/listener container should start automatically
        factory.setAutoStartup(kafkaListenerAutoStartup);

        return factory;
    }


}
