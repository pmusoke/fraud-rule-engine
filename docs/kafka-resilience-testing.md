# Kafka Resilience and Recovery Testing

## 1. Overview

Resilience testing was conducted to assess the fraud rule engine's ability to handle temporary infrastructure failures, recover failed transactions and resume normal transaction processing without requiring an application restart.

Testing was conducted on 27 November 2026 using the Docker Compose deployment of the fraud rule engine.

### 1.1 Testing Objectives

The objectives of resilience testing were to verify that:

1. Transaction processing is retried when PostgreSQL becomes unavailable.
2. Transactions that exhaust their retry attempts are published to the dead-letter topic with the appropriate failure classification.
3. Database connectivity is restored following PostgreSQL recovery.
4. The application remains operational during temporary Kafka unavailability.
5. Database accessibility is maintained during Kafka unavailability.
6. Unsuccessful DLT replay requests do not create incorrect replay claims.
7. Kafka consumers automatically reconnect following broker recovery.
8. Previously failed transactions can be successfully replayed.
9. Replayed transactions are correctly evaluated and persisted.
10. Normal transaction processing resumes following infrastructure recovery.


## 2. Testing Environment

Resilience testing was done using the local Docker Compose deployment of the fraud rule engine.

### 2.1 Infrastructure

| Component | Technology | Purpose |
|---|---|---|
| Fraud Rule Engine | Java 21 / Spring Boot | Transaction consumption, fraud evaluation and DLT replay |
| Message Broker | Apache Kafka 4.0.0 | Transaction ingestion and dead-letter topic management |
| Database | PostgreSQL 17 | Transaction, evaluation, rule and replay claim persistence |
| Identity Provider | Keycloak 26.4.7 | Authentication and JWT issuance |
| Container Management | Docker Compose | Infrastructure deployment and controlled failure simulation |
| Health Monitoring | Spring Boot Actuator | Application liveness and readiness verification |

### 2.2 Kafka Configuration

The following Kafka topics were configured:

| Topic | Partitions | Replication Factor |
|---|---:|---:|
| fraud-transactions | 3 | 1 |
| fraud-transactions.DLT | 3 | 1 |
| fraud-transactions.DLT.INVALID | 3 | 1 |

The fraud rule engine uses the consumer group `fraud-engine-group`.

Transaction processing failures classified as retryable are subject to three retry attempts following the initial failed attempt, with a configured backoff interval of 1,000 milliseconds.

### 2.3 Testing Methodology

Infrastructure failures were simulated by stopping and subsequently restarting individual Docker containers while keeping the fraud rule engine running.

The following tools were used to verify application behaviour:

- Docker Compose for infrastructure failure simulation and recovery.
- Kafka command-line utilities for transaction publication, consumer group inspection and topic offset verification.
- Application logs for retry attempts, failure classification and processing activity.
- Postman for authenticated DLT replay requests and application health checks.
- PostgreSQL queries for verification of persisted transactions, fraud evaluations and replay claims.

### 2.4 Fraud Rule Configuration

Four active score-based fraud rules were configured during testing.

| Rule ID | Condition | Weight |
|---|---|---:|
| 1 | Amount > 30,000 | 30 |
| 2 | Amount > 25,000 AND (Country = UG OR Currency = USD) | 40 |
| 4 | Amount > 20,000 AND Device Type = MOBILE | 40 |
| 5 | Amount > 50,000 | 40 |

The fraud score threshold was 70, with transactions meeting or exceeding this threshold being flagged.

The expected fraud evaluation results were determined independently using these rule configurations.

## 3. PostgreSQL Failure and Dead-Letter Topic Handling

### 3.1 Objective

To confirm that temporary database unavailability will not result in the silent loss of a transaction consumed from Kafka.

### 3.2 Baseline Verification

Before simulating the database failure, the Kafka consumer group was inspected to see the initial processing state.

| Topic | Partition | Current Offset | End Offset | Consumer Lag |
|---|---:|---:|---:|---:|
| fraud-transactions | 0 | 379 | 379 | 0 |
| fraud-transactions | 1 | 369 | 369 | 0 |
| fraud-transactions | 2 | 395 | 395 | 0 |
| fraud-transactions.DLT | 0 | 0 | 0 | 0 |
| fraud-transactions.DLT | 1 | 0 | 0 | 0 |
| fraud-transactions.DLT | 2 | 1 | 1 | 0 |

All partitions had zero consumer lag before the failure simulation.

### 3.3 Failure Simulation

The PostgreSQL container was stopped using:

```bash
docker compose stop postgres
```

The following transaction was then published to the `fraud-transactions` topic:

```json
{
  "transactionId": "TXN-KAFKA-OUTAGE-001",
  "customerId": "CUST-1001",
  "amount": 60000,
  "currency": "USD",
  "transactionType": "TRANSFER",
  "timestamp": "2026-11-27T08:35:00Z",
  "country": "UG",
  "deviceType": "MOBILE"
}
```

Under normal operating circumstances, this transaction would match all four active fraud rules, resulting in a fraud score of 150.

### 3.4 Observed Retry Behaviour

Application logs confirmed that the initial processing attempt failed because a database connection could not be established.

Three subsequent retry attempts were observed.

| Attempt | Approximate Time (UTC) | Result |
|---|---|---|
| Initial attempt | 08:41:52 | Failed |
| Retry 1 | 08:42:24 | Failed |
| Retry 2 | 08:42:55 | Failed |
| Retry 3 | 08:43:26 | Failed |

Although the configured retry backoff was one second, the observed intervals were longer due to database connection acquisition timeouts of approximately 30 seconds.

### 3.5 Dead-Letter Topic Verification

Following all of the retry attempts, the transaction was published to the `fraud-transactions.DLT` topic.

Inspection of the dead-letter topic confirmed the following:

| Attribute | Observed Value |
|---|---|
| Transaction ID | TXN-KAFKA-OUTAGE-001 |
| DLT partition | 2 |
| DLT offset | 1 |
| Failure classification | DATABASE_UNAVAILABLE |
| Original transaction payload | Preserved |

The end offset of partition 2 of the dead-letter topic increased from 1 to 2, confirming the publication of an additional record.

The failure classification and preserved transaction payload provide the information required to identify and subsequently replay the failed transaction.

### 3.6 Database Recovery

PostgreSQL was restarted using:

```bash
docker compose start postgres
```

Following database recovery, the application readiness endpoint returned:

- HTTP status: 200 OK
- Health status: UP

Database accessibility was restored without restarting the fraud rule engine.

### 3.7 Test Results

| Test | Expected Behaviour | Observed Behaviour | Result |
|---|---|---|---|
| Database connection failure | Processing fails | Processing failed | PASS |
| Retry mechanism | Three retry attempts | Three retry attempts observed | PASS |
| Retry exhaustion | Transaction published to DLT | DLT record confirmed | PASS |
| Failure classification | DATABASE_UNAVAILABLE | DATABASE_UNAVAILABLE | PASS |
| Payload preservation | Original payload retained | Original payload retained | PASS |
| Database recovery | Database accessibility restored | Readiness returned UP | PASS |
| Application restart | Not required | No application restart performed | PASS |

The test demonstrated that the failed transaction was preserved in Kafka following retry exhaustion and remained available for subsequent reprocessing.

## 4. Kafka Failure and Unsuccessful DLT Replay

### 4.1 Objective

To comfirm the application behaviour during temporary Kafka unavailability while PostgreSQL remains working, with particular emphasis on preventing incorrect replay claim creation.

### 4.2 Failure Simulation

Following successful PostgreSQL recovery, the Kafka container was stopped using:

```bash
docker compose stop kafka
```

The fraud rule engine and PostgreSQL containers remained running throughout the failure simulation.

### 4.3 Application Health Verification

The application liveness and readiness endpoints were inspected while Kafka was unavailable.

| Endpoint | HTTP Status | Health Status |
|---|---|---|
| /actuator/health/liveness | 200 OK | UP |
| /actuator/health/readiness | 200 OK | UP |

The liveness result confirmed that the application remained operational.

The readiness result confirmed that the application could continue accessing its fraud rule configuration in PostgreSQL.

The readiness endpoint does not confirm the Kafka connectivity. A readiness status of UP during this scenario does not indicate that Kafka transaction ingestion is available.

### 4.4 DLT Replay Attempt

An authenticated replay request was submitted through Postman for the transaction preserved during the PostgreSQL failure simulation.

```http
POST /api/admin/dlt/reprocess?partition=2&offset=1
```

The following response was observed:

| Attribute | Observed Value |
|---|---|
| HTTP status | 500 Internal Server Error |
| Response time | 251 milliseconds |
| Stack trace exposed to client | No |
| Replay successful | No |

Application logs identified the following exception:

```text
KafkaException: Failed to construct kafka consumer
```

The underlying cause was:

```text
ConfigException: No resolvable bootstrap urls given in bootstrap.servers
```

The replay request failed during Kafka consumer construction, before the application could retrieve the dead-letter record, create a replay claim or attempt republication.

### 4.5 Replay Claim Verification

The database was queried to determine whether the unsuccessful replay request had created a replay claim.

```sql
SELECT *
FROM dlt_replay_requests
WHERE transaction_id = 'TXN-KAFKA-OUTAGE-001';
```

The query returned zero rows.

This confirmed that the unsuccessful replay request did not create an incorrect replay claim or falsely record a successful replay.

### 4.6 Replay Publication Failure

The runtime failure simulation demonstrated failure during Kafka consumer construction rather than during Kafka publication.

Failure during replay publication is separately covered by the automated test:

`DltReprocessingServiceImplTest.shouldKeepReplayClaimsAsClaimedWhenKafkaPublicationFails()`

This test simulates an unsuccessful Kafka publication and verifies that:

- An exception is raised when publication cannot be confirmed.
- The replay claim remains in the CLAIMED state.
- A replay attempt identifier is retained.
- The replay is not incorrectly marked as PUBLISHED or COMPLETED.

The replay claim mechanism therefore distinguishes between a replay attempt and confirmed publication.

### 4.7 Test Results

| Test | Expected Behaviour | Observed Behaviour | Result |
|---|---|---|---|
| Application liveness | Application remains operational | Liveness UP | PASS |
| Database accessibility | Fraud rules remain accessible | Readiness UP | PASS |
| Replay during Kafka outage | Request fails | HTTP 500 | PASS |
| Sensitive error information | Stack trace not exposed | Generic error response | PASS |
| Replay claim integrity | No incorrect claim created | Zero matching rows | PASS |
| Application restart | Not required | No restart performed | PASS |

The runtime test demonstrated that temporary Kafka unavailability did not terminate the application or prevent access to the database. The unsuccessful replay request returned an error without creating an incorrect replay claim.

## 5. Kafka Recovery and Successful DLT Replay

### 5.1 Objective

To confirm that the fraud rule engine automatically reconnects to Kafka following broker recovery and can successfully replay, evaluate and persist a previously failed transaction without requiring an application restart.

### 5.2 Kafka Recovery

The Kafka container was restarted using:

```bash
docker compose start kafka
```

The fraud rule engine remained running throughout the recovery process.

### 5.3 Consumer Reconnection Verification

The Kafka consumer group was inspected following broker recovery using:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server kafka:29092 \
  --describe \
  --group fraud-engine-group
```

The following consumer group state was observed:

| Topic | Partition | Current Offset | End Offset | Consumer Lag |
|---|---:|---:|---:|---:|
| fraud-transactions | 0 | 379 | 379 | 0 |
| fraud-transactions | 1 | 369 | 369 | 0 |
| fraud-transactions | 2 | 396 | 396 | 0 |
| fraud-transactions.DLT | 0 | 0 | 0 | 0 |
| fraud-transactions.DLT | 1 | 0 | 0 | 0 |
| fraud-transactions.DLT | 2 | 2 | 2 | 0 |

All six partitions were assigned to active consumers, with zero consumer lag.

The consumer identifiers remained unchanged from those observed before the outage, demonstrating that the existing consumers successfully reconnected to Kafka.

### 5.4 Successful DLT Replay Request

The same authenticated replay request that previously failed during Kafka unavailability was then resubmitted through Postman.

```http
POST /api/admin/dlt/reprocess?partition=2&offset=1
```

The following response was observed:

| Attribute | Observed Value |
|---|---|
| HTTP status | 200 OK |
| Response time | 624 milliseconds |
| Response body | DLT record inspected |

The successful HTTP response indicated that the replay publication had been acknowledged. However, this response alone did not confirm if the transaction had been successfully evaluated and persisted.

Additional database verification was therefore performed.

### 5.5 Replay Claim Verification

The replay claim was inspected using:

```sql
SELECT *
FROM dlt_replay_requests
WHERE transaction_id = 'TXN-KAFKA-OUTAGE-001';
```

The following results were observed:

| Attribute | Observed Value |
|---|---|
| Number of matching records | 1 |
| Replay claim ID | 6 |
| Transaction ID | TXN-KAFKA-OUTAGE-001 |
| DLT partition | 2 |
| DLT offset | 1 |
| Replay status | COMPLETED |
| Replay attempt ID | 3d6d2998-e0e6-4106-a308-bbb04d66f1ac |

The replay claim had reached the COMPLETED state, with the original DLT partition and offset retained and a unique replay attempt identifier recorded.

### 5.6 Transaction Evaluation Verification

The transaction and its associated fraud evaluation were confirmed using:

```sql
SELECT
    t.transaction_id,
    t.evaluation_status,
    te.fraud_score,
    te.flagged,
    te.decision_reason
FROM transactions t
JOIN transaction_evaluations te
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-KAFKA-OUTAGE-001';
```

The expected fraud score was calculated using the four active fraud rules:

| Rule ID | Condition Satisfied | Expected Score Contribution |
|---|---|---:|
| 1 | Amount > 30,000 | 30 |
| 2 | Amount > 25,000 AND (Country = UG OR Currency = USD) | 40 |
| 4 | Amount > 20,000 AND Device Type = MOBILE | 40 |
| 5 | Amount > 50,000 | 40 |
| **Total** | | **150** |

The evaluation was compared against the expected results:

| Attribute | Expected Value | Actual Value | Result |
|---|---|---|---|
| Number of matching records | 1 | 1 | PASS |
| Evaluation status | COMPLETED | COMPLETED | PASS |
| Fraud score | 150 | 150 | PASS |
| Flagged | True | True | PASS |
| Decision reason | SCORE_THRESHOLD_EXCEEDED | SCORE_THRESHOLD_EXCEEDED | PASS |

### 5.7 Test Results

| Test | Expected Behaviour | Observed Behaviour | Result |
|---|---|---|---|
| Consumer reconnection | Automatic reconnection | Existing consumers reconnected | PASS |
| Partition assignment | All six partitions assigned | All six partitions assigned | PASS |
| Replay request | Successful publication | HTTP 200 | PASS |
| Replay claim status | COMPLETED | COMPLETED | PASS |
| Transaction persistence | One matching transaction and evaluation | One matching record returned | PASS |
| Fraud score accuracy | 150 | 150 | PASS |
| Fraud decision accuracy | Flagged | Flagged | PASS |
| Application restart | Not required | No restart performed | PASS |

The test showed a successful Kafka consumer reconnection and recovery of a previously failed transaction. The recovered transaction was correctly evaluated and persisted, and its associated replay claim reached the COMPLETED state without requiring an application restart.

## 6. Resumption of Normal Transaction Processing

### 6.1 Objective

To confirm that normal transaction ingestion, fraud evaluation and persistence continue as normal after Kafka recovery without needing an application restart.

### 6.2 Transaction Publication

Following the successful replay of the previously failed transaction, a new transaction was published to the `fraud-transactions` topic.

```json
{
  "transactionId": "TXN-KAFKA-RECOVERY-001",
  "customerId": "CUST-1002",
  "amount": 5000,
  "currency": "ZAR",
  "transactionType": "TRANSFER",
  "timestamp": "2026-11-27T09:15:00Z",
  "country": "ZA",
  "deviceType": "MOBILE"
}
```

A low-value transaction was deliberately selected to verify that non-suspicious transactions could also be correctly evaluated following infrastructure recovery.

Based on the active fraud rule configuration, none of the four rules were expected to match this transaction.

### 6.3 Transaction Evaluation Verification

The persisted transaction and fraud evaluation were inspected using:

```sql
SELECT
    t.transaction_id,
    t.evaluation_status,
    te.fraud_score,
    te.flagged,
    te.decision_reason
FROM transactions t
JOIN transaction_evaluations te
    ON te.transaction_id = t.id
WHERE t.transaction_id = 'TXN-KAFKA-RECOVERY-001';
```

The following results were observed:

| Attribute | Expected Value | Actual Value | Result |
|---|---|---|---|
| Number of matching records | 1 | 1 | PASS |
| Evaluation status | COMPLETED | COMPLETED | PASS |
| Fraud score | 0 | 0 | PASS |
| Flagged | False | False | PASS |
| Decision reason | BELOW_THRESHOLD | BELOW_THRESHOLD | PASS |

### 6.4 Test Results

| Test | Expected Behaviour | Observed Behaviour | Result |
|---|---|---|---|
| Transaction ingestion | New transaction consumed | Transaction successfully processed | PASS |
| Transaction persistence | One matching transaction and evaluation | One matching record returned | PASS |
| Fraud score accuracy | 0 | 0 | PASS |
| Fraud decision accuracy | Not flagged | Not flagged | PASS |
| Application restart | Not required | No restart performed | PASS |

The test showed that normal transaction processing successfully continued after the infrastructure recovery. The new transaction was consumed, evaluated and persisted with the expected fraud score and decision, without needing an application restart.

## 7. Overall Testing Results and Conclusion

### 7.1 Testing Objective Reconciliation

| No. | Testing Objective | Supporting Section | Result |
|---:|---|---|---|
| 1 | Retry transaction processing during PostgreSQL unavailability | 3.4 | PASS |
| 2 | Publish failed transactions to the DLT with the appropriate failure classification | 3.5 | PASS |
| 3 | Restore database connectivity following PostgreSQL recovery | 3.6 | PASS |
| 4 | Maintain application liveness during Kafka unavailability | 4.3 | PASS |
| 5 | Maintain database accessibility during Kafka unavailability | 4.3 | PASS |
| 6 | Prevent incorrect replay claim creation during unsuccessful replay requests | 4.5 | PASS |
| 7 | Automatically reconnect Kafka consumers following broker recovery | 5.3 | PASS |
| 8 | Successfully replay previously failed transactions | 5.4–5.5 | PASS |
| 9 | Correctly evaluate and persist replayed transactions | 5.6 | PASS |
| 10 | Resume normal transaction processing following infrastructure recovery | 6.3 | PASS |

All ten defined testing objectives were successfully achieved.

### 7.2 Transaction Evaluation Reconciliation

| Attribute | Replayed Transaction | New Transaction |
|---|---|---|
| Transaction ID | TXN-KAFKA-OUTAGE-001 | TXN-KAFKA-RECOVERY-001 |
| Expected fraud score | 150 | 0 |
| Actual fraud score | 150 | 0 |
| Expected flagged status | True | False |
| Actual flagged status | True | False |
| Evaluation status | COMPLETED | COMPLETED |
| Matching transaction and evaluation records | 1 | 1 |
| Result | PASS | PASS |

Both persisted fraud evaluations matched their independently calculated expected scores and decisions.

### 7.3 Conclusion

The controlled infrastructure failure simulations shows the fraud rule engine's ability to handle temporary PostgreSQL and Kafka unavailability and recover transaction processing.

The retry mechanism, dead-letter topic and replay claim mechanism collectively supported the preservation and subsequent recovery of the failed transaction.

The application remained working during the simulated infrastructure failures, automatically reconnected to Kafka following broker recovery and successfully resumed transaction processing without needing an application restart.

The results show application-level resilience and recovery within the tested single-broker Docker Compose environment. Initial transaction publication by upstream banking systems and Kafka cluster-level high availability were outside the scope of these tests.

All ten testing objectives were achieved using the existing application implementation, without needing application code changes.