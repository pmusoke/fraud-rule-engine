package com.fraudengine.fraudruleengine.service.impl;

import com.fraudengine.fraudruleengine.enums.ReplayStatus;
import com.fraudengine.fraudruleengine.models.DltReplayRequest;
import com.fraudengine.fraudruleengine.service.DltReplayClaimService;
import com.fraudengine.fraudruleengine.service.DltReprocessingService;
import org.springframework.kafka.support.SendResult;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.TopicPartition;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.sql.Time;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.apache.kafka.common.header.Header;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.producer.ProducerRecord;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class DltReprocessingServiceImpl implements DltReprocessingService {

    private static final Logger log = LoggerFactory.getLogger(DltReprocessingServiceImpl.class);

    private final ConsumerFactory<String, String> consumerFactory;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final DltReplayClaimService dltReplayClaimService;

    public DltReprocessingServiceImpl(ConsumerFactory<String, String> consumerFactory, KafkaTemplate<String, String> kafkaTemplate, JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, DltReplayClaimService dltReplayClaimService) {
        this.consumerFactory = consumerFactory;
        this.kafkaTemplate = kafkaTemplate;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.dltReplayClaimService = dltReplayClaimService;
    }

    @Override
    public void reprocess(int partition, long offset) {
        // which partition of fraud-transactions.DLT we want to inspect
        // the position of the record we want to retrieve from within the partition

        // this is additional configuration for the kafka consumer thats to be created/ the collector worker thats to be created
        Properties properties = new Properties();
        // disabling the automatic offset commits because this consumer is used to inspect a specific DLT record.
        properties.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);

        // try creating a consumer/collection worker. this worker belongs to team/group frault-dlt-admin. this worker will
        // not automatically commit offsets
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("fraud-dlt-admin", null, null, properties)) {

            // the exact topic and partition we are reading from
            TopicPartition topicPartition = new TopicPartition("fraud-transactions.DLT", partition);

            // tells the consumer/collection worker, which partition its responsible for reading. this is a list of one
            // topic partition
            consumer.assign(List.of(topicPartition));

            // this positions the consumer at the requested offset, within the partition
            consumer.seek(topicPartition, offset);

            // poll is a method a consumer/collection worker uses to retreive available recors from
            // the assigned partition and offset. wait for 5 seconds. A single poll can return
            // multiple records
            ConsumerRecords<String, String> consumerRecords = consumer.poll(Duration.ofSeconds(5));

            // track whether the requested DLT record has been located
            boolean found = false;

            // poll may return multiple offsets, thus the purpose of this for loop is to find the exact offset
            for (ConsumerRecord<String, String> consumerRecord: consumerRecords ) {

                // check if this consumer record has the requested offset
                if (consumerRecord.offset() == offset) {
                    // mark the requested record as found
                    found = true;


                    // failure reason could be unknown, transaction conflict, invalid json or database
                    // unavailable. we are getting the header of the kafka record. we are getting the last header
                    // because kakfa records can have multiple headers with the same name
                    Header failureReasonHeader = consumerRecord.headers().lastHeader("failure-reason");

                    // to replay a failed transaction, a failure reason is needed, this cant be null
                    if (failureReasonHeader == null) {
                        throw new IllegalStateException("DLT record has no failure-reason header");
                    }

                    // the header is stored as bytes. failure reason has a key:value set up. the value of
                    // the failure reason is obtained, and this is converted from bytes back to String
                    String failureReason = new String(failureReasonHeader.value(), StandardCharsets.UTF_8);

                    log.atInfo()
                            .addKeyValue("event", "DLT_REPLAY_REQUESTED")
                            .addKeyValue("dltPartition", partition)
                            .addKeyValue("dltOffset", offset)
                            .addKeyValue("failureReason", failureReason)
                            .log("DLT record retrieved for replay");


                    // if the failure reason is not Database unavailable, this DLT record is not eligible for
                    // replay, and an exception is thrown.
                    if (!failureReason.equals("DATABASE_UNAVAILABLE")) {
                        throw new IllegalStateException("DLT record is not eligible for replay: " + failureReason);
                    }

                    log.atInfo()
                            .addKeyValue("event", "DLT_REPLAY_ELIGIBLE")
                            .addKeyValue("dltPartition", partition)
                            .addKeyValue("dltOffset", offset)
                            .log("DLT record passed failure-reason eligibility check");

                    // the kakfa record value is being obtained into a json node, so that individual json properties
                    // can be inspected without deserializing the whole record into a transactionDto
                    JsonNode transactionJson = objectMapper.readTree(consumerRecord.value());

                    // this is checking if the parsed json exists and if the root is a Json object
                    if ( transactionJson == null || !transactionJson.isObject()) {
                        throw new IllegalArgumentException("DLT record must contain a JSON object");
                    }

                    // from the json node, the transactionId is obtained
                    JsonNode transactionIdNode = transactionJson.get("transactionId");

                    // transactionidnode cant be null; has to be a string, and cant be blank
                    if (transactionIdNode == null || !transactionIdNode.isString() || transactionIdNode.asString().isBlank()) {
                        throw new IllegalArgumentException("DLT record has an invalid transactionId");
                    }

                    // once the above validation passes, we can extract the transaction id from the transactionIdNode
                    String transactionId = transactionIdNode.asString();

                    log.atInfo()
                            .addKeyValue("event", "DLT_REPLAY_TRANSACTION_IDENTIFIED")
                            .addKeyValue("transactionId", transactionId)
                            .addKeyValue("dltPartition", partition)
                            .addKeyValue("dltOffset", offset)
                            .log("Transaction identified from DLT record");

                    try {
                        // basic PostgreSQL query to see if it can be executed. if query successful, the application
                        // can communicate with the database and SQL. on paper, result should be 1
                        Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);

                        // if result does not equal 1, an exception is thrown
                        if (!Integer.valueOf(1).equals(result)) {
                            throw new IllegalStateException("Database health check returned an unexpected result");
                        }

                        log.atInfo()
                                .addKeyValue("event", "DLT_REPLAY_DATABASE_AVAILABLE")
                                .addKeyValue("dltPartition", partition)
                                .addKeyValue("dltOffset", offset)
                                .log("Database health check passed for DLT replay");
                    } catch (DataAccessException exception) {
                        // if PostgresSQL unavailable, stop the replay of the transaction
                        throw new IllegalStateException("Cannot replay transaction: database is unavailable", exception);
                    }

                    // this is checking if the transaction has already been completed/evaluated
                    Boolean alreadyCompleted = jdbcTemplate.queryForObject("SELECT EXISTS(SELECT 1 FROM transactions WHERE transaction_id = ? AND evaluation_status = 'COMPLETED')", Boolean.class, transactionId);

                    // if alreadyCompleted is true, a replay should not take place, should be rejected, throw a conflict error
                    if (Boolean.TRUE.equals(alreadyCompleted)) {

                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Transaction has already been completed: " + transactionId);
                    }

                    // checks if a replay claim already exists for this transaction. A claim tracks replay attempts and helps
                    // prevent conflicting replays
                    Optional<DltReplayRequest> existingClaim = dltReplayClaimService.findByTransactionId(transactionId);

                    if (existingClaim.isPresent()) {
                        // if the claim does exist, retrieve the claim
                        DltReplayRequest claim = existingClaim.get();

                        log.atInfo()
                                .addKeyValue("event", "DLT_REPLAY_CLAIM_FOUND")
                                .addKeyValue("claimId", claim.getId())
                                .addKeyValue("replayStatus", claim.getReplayStatus().name())
                                .addKeyValue("dltPartition", partition)
                                .addKeyValue("dltOffset", offset)
                                .log("Existing DLT replay claim found");

                        // if the claims partition and offset differs from that of the requests(DLTs), throw an exception
                        if (!claim.getDltPartition().equals(consumerRecord.partition()) || !claim.getDltOffset().equals(consumerRecord.offset())) {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Replay claim belongs to a different DLT record");
                        }

                        // obtain the replay status of the claim
                        ReplayStatus status = claim.getReplayStatus();

                        // if the status is not claimed and it is not failed, reject the replay. conflict with the status
                        if (status != ReplayStatus.CLAIMED && status != ReplayStatus.FAILED) {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Replay claim is not eligible for recovery. Status: " + status);
                        }

                        // generation of attempt id
                        String attemptId = UUID.randomUUID().toString();

                        // indicates of a replay claim was acquired successfully or not
                        boolean acquired;

                        // acquire the existing replay claim for another attempt.
                        if (status == ReplayStatus.FAILED) {
                            // attempt to retry a previously failed replay.
                            acquired = dltReplayClaimService.acquireFailedRetry(claim.getId(), attemptId);
                        } else {
                            // attempt to recover an existing claimed replay
                            acquired = dltReplayClaimService.acquireRetry(claim.getId(), attemptId);
                        }

                        // if acquired failed, means replay of transaction was not eligible for another attempt
                        if (!acquired) {
                            throw new ResponseStatusException(HttpStatus.CONFLICT, "Replay claim is not yet eligible for another attempt");
                        }


                        publishReplaySafely(claim.getId(), transactionId, consumerRecord.value(), attemptId);

                        break;
                    }

                    // if no claim/attempt was found in sql, we create a replay request
                    DltReplayRequest dltReplayRequest = new DltReplayRequest();

                    // setting the replay requests transaction id
                    dltReplayRequest.setTransactionId(transactionId);
                    // setting the replay requests partition
                    dltReplayRequest.setDltPartition(consumerRecord.partition());
                    // setting the replay requests offset
                    dltReplayRequest.setDltOffset(consumerRecord.offset());
                    // setting the replay requests status to claimed
                    dltReplayRequest.setReplayStatus(ReplayStatus.CLAIMED);

                    // setting when the claim was created, as well as setting when the last attempt was
                    Instant now = Instant.now();
                    dltReplayRequest.setClaimedAt(now);
                    dltReplayRequest.setLastAttemptAt(now);

                   DltReplayRequest savedClaim;

                    try {
                        // saving the replay claim to postgres
                        savedClaim = dltReplayClaimService.claim(dltReplayRequest);

                        log.atInfo()
                                .addKeyValue("event", "DLT_REPLAY_CLAIM_CREATED")
                                .addKeyValue("claimId", savedClaim.getId())
                                .addKeyValue("dltPartition", partition)
                                .addKeyValue("dltOffset", offset)
                                .addKeyValue("replayStatus", savedClaim.getReplayStatus().name())
                                .log("New DLT replay claim created");

                    } catch(DataIntegrityViolationException exception) {
                        // throw a conflict response when database constraints are violated, such as another request
                        // creating a claim for the same transaction
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Unable to create replay claim due to a database constraint violation", exception);
                    }

                    // generating a unique identifier for this specific replay attempt
                    String attemptId = UUID.randomUUID().toString();

                    // assigning the replay attempt id to the saved claim id
                    dltReplayClaimService.assignReplayAttemptId(savedClaim.getId(), attemptId);

                    // try to republish the original transaction to kafka using saved claim and its attempt id
                    publishReplaySafely(savedClaim.getId(), transactionId, consumerRecord.value(), attemptId);


                    break;
                }
            }

            // if nothing was found at the partition or offset was found, no publication to kafka will take place
            if (!found) {
                throw new IllegalArgumentException("No DLT record found at partition " + partition + ", offset " + offset);
            }


        }
    }

    private void publishReplay(Long claimId, String transactionId, String payload, String attemptId) throws InterruptedException, ExecutionException, TimeoutException {

        // constructing a kafka record containing the original transaction json. the transactionid is used as the key
        // and fraud-transactions(the original topic) is the destination
        ProducerRecord<String, String> record = new ProducerRecord<>("fraud-transactions", transactionId, payload);

        // adding to the kafka record, the header containing the replay attempt id, which is converted into bytes
        record.headers().add("replay-attempt-id", attemptId.getBytes(StandardCharsets.UTF_8));

        // sending of the record to kafka. future represents the result of an operation that may finish latter.
        CompletableFuture<SendResult<String, String>> future = kafkaTemplate.send(record);

        // SendResult represents information about a successful kafka send. contains metadata about the published
        // record such as the partition and offset. Wait for 10 seconds for Kafka to send to complete. IF successful,
        // retreive the publication result, otherwise an exception is thrown
        SendResult<String, String> result = future.get(10, TimeUnit.SECONDS);

        log.atInfo()
                .addKeyValue("event", "DLT_REPLAY_PUBLISHED")
                .addKeyValue("claimId", claimId)
                .addKeyValue("transactionId", transactionId)
                .addKeyValue("kafkaTopic", result.getRecordMetadata().topic())
                .addKeyValue("kafkaPartition", result.getRecordMetadata().partition())
                .addKeyValue("kafkaOffset", result.getRecordMetadata().offset())
                .log("DLT replay publication acknowledged by Kafka");

        dltReplayClaimService.markPublished(claimId);
    }

    private void publishReplaySafely(Long claimId, String transactionId, String payload, String attemptId) {

        try {
            publishReplay(claimId, transactionId, payload, attemptId);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for kafka acknowledgement", exception);
        } catch (ExecutionException | TimeoutException exception) {
            throw new IllegalStateException("Kafka replay publication was not confirmed", exception);
        }

    }
}
