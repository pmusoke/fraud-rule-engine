# Fraud Rule Engine - Performance Testing

## 1. Overview

The performance testing framework assesses the Fraud Rule Engine's ability to consume, evaluate and persist transactions under varying workloads.

The framework consists of two Python scripts:
- Generate_transactions.py - Generates synthetic transactions, publishes them to Kafka, tracks delivery acknowledgements and measures publishing and processing throughput
- reconcile_results.py - Reconciles expected transaction evaluation outcomes against the actual results stored in PostgreSQL and calculates latency statistics

The framework evaluates the processing performance and the integrity of transaction evaluation results.

## 2. Testing Objectives
The performance test addresses four objectives

### 2.1 Completeness
- Verify that Kafka acknowledges all generated transactions
- Verify that PostgreSQL has all the published test transactions and that these transactions are successfully evaluated
- Verify that an individual rule evaluation result exists for every applicable rule

### 2.2 Accuracy
- Verify that calculated fraud scores ties to the predetermined expected scores
- Verify that fraud flags and decisions are correct
- Verify that individual rule matches, applied weights and recorded rule versions tie back to the expected results

### 2.3 Validity
- Verify that within the test run that there's no duplicate transactions or transaction evaluations persisted
- Verify that duplicate individual rule evaluation result are not persisted
- Identify unexpected transactions or rule evaluations within the test run

### 2.4 Timeliness
- Measure Kafka publishing throughput
- Measure committed transaction processing throughput
- Measure transaction ingestion, evaluation and decision latency
- Calculate minimum, maximum, mean, median, P95 and P99 latency results
- Verify that the Kafka consumer group catches up with the published transaction workload


## 3. Testing Environment and Prerequisites

### 3.1 Testing Environment

Performance testing was done in a local Docker Compose environment using the below technologies:

 | Component | Technology |
 |---------- | ---------- |
| Host machine     | Apple MacBook Air M2            |
| Application | Java 21/Spring Boot            |
| Message broker            | Apache Kafka 4.0.0                                |
| Database             | PostgreSQL 17                                |
| Container orchestration             | Docker Compose                                |
| Performance testing language             | Python 3.13.3                                |
| Kafka Python client             | confluent-kafka                                |
| PostgreSQL Python client             | psycopg                                |

The Kafka transaction topic is made up of three partitions with a replication factor for one. During testing, all three transaction partitions got assigned to a single consumer

### 3.2 Application Prerequisites

Before executing the performance tests:
- Docker Compose environment must be running.
- The Fraud Rule Engine must be running and consuming transactions from Kafka
- PostgreSQL must be accessible from the host machine
- The required Kafka topics must exist
- The database has to contain the rule configuration specified in Section 4
- The fraud score threshold must be set to 70 (the default configured value; confirm it with `GET /api/v1/fraud-configuration` or in the frontend's Fraud Configuration tab)

### 3.3 Connection Configuration

The performance testing scripts use the following connection settings:

| Component | Technology |
|---------- | ---------- |
| Kafka bootstrap server     | localhost:9092            |
| Kafka transaction topic | fraud-transactions            |
| Kafka consumer group           | fraud-engine-group                                |
| PostgreSQL host             | localhost                                |
| PostgreSQL port             | 5433                                |
| PostgreSQL database          | frauddb                                |
| PostgreSQL username             | frauduser                                |
| PostgreSQL password            | DB_PASSWORD environment variable                                |


 Database connections established by the performance testing scripts are configured as read-only to prevent unintentional changes to the application data

### 3.4 Python Environment Setup

From the project root, create a Python virtual environment:
```
python3 -m venv performance-tests/.venv
```

Activate the virtual environment:
```
source performance-tests/.venv/bin/activate
```

Install the required dependencies:
```
pip install -r performance-tests/requirements.txt
```
Configure the database password as an environment variable:
```
export DB_PASSWORD='<your-database-password>'
```

### 3.5 Generated Test Artifacts

Each performance test generates a unique run identifier and a corresponding JSON results file in the performance-tests/results/directory.

These files have the expected transaction outcomes, Kafka delivery acknowledgement information and measured batch throughput.

Generated results, Python virtual environments and Python cache files are excluded from version control.

## 4. Rule Configuration

Performance testing was done using four active, score-based (SOFT) fraud detection rules.

The rule configuration remained the same throughout the performance tests to ensure that there was consistency and comparability between test runs.

### 4.1 Active Rules

| Rule ID | Version | Rule Name | Weight |
|---|---|---|---:|
| 1 | 2 | High Value Transaction | 30 |
| 2 | 1 | High Value And (Uganda Or USD) | 40 |
| 4 | 2 | New Device High Value Transfer Test | 40 |
| 5 | 2 | High Value Transaction - Logging Test | 40 |

### 4.2 Rule Conditions

| Rule ID | Conditions |
|---|---|
| 1 | Amount > 30,000 |
| 2 | Amount > 25,000 AND (Country = UG OR Currency = USD) |
| 4 | Amount > 20,000 AND Device Type = MOBILE |
| 5 | Amount > 50,000 |

### 4.3 Fraud Scoring

Each transaction is assessed against all four active rules.

When a SOFT rule matches a transaction, its configured weight is added to the transaction's total fraud score.

When a SOFT rule does not match, the weight applied is zero.

The fraud scoring configuration used during testing is:

| Parameter | Value |
|---|---:|
| Active rules | 4 |
| Minimum possible fraud score | 0 |
| Maximum possible fraud score | 150 |
| Fraud score threshold | 70 |

A transaction is flagged when its total fraud score is greater than or equal to 70.

An individual rule evaluation result is persisted for each of the four rules, regardless of whether the rule matches the transaction.

### 4.4 Rule Configuration Dependencies

The performance testing scripts uses expected outcomes which had previously been determined, based on the rule configuration documented above.

The reconciliation script validates individual rule results against specific rule IDs, weights and version numbers.

Reproducing these tests needs the same rule configuration to exist in PostgreSQL, with no additions to the active rules.

A fresh application installation doesn't automatically create this exact configuration. The rules must be configured accordingly, or the expected rule identifiers, versions and outcomes within the performance testing scripts has to be updated to match the new environment.

## 5. Synthetic Transaction Scenarios

Five transaction scenarios were predetermined and were designed to test a different combinations of fraud rule matches, fraud scores and flagging decisions.

### 5.1 Transaction Inputs

| Scenario | Amount | Country | Currency | Device Type |
|---|---:|---|---|---|
| A | 5,000 | ZA | ZAR | MOBILE |
| B | 35,000 | ZA | ZAR | MOBILE |
| C | 35,000 | UG | USD | MOBILE |
| D | 60,000 | UG | USD | MOBILE |
| E | 30,000 | UG | USD | MOBILE |

All generated transactions have a transaction type of TRANSFER.

### 5.2 Expected Rule Evaluation Outcomes

| Scenario | Rule 1 | Rule 2 | Rule 4 | Rule 5 | Expected Score | Flagged |
|---|---|---|---|---|---:|---|
| A | No | No | No | No | 0 | False |
| B | Yes | No | Yes | No | 70 | True |
| C | Yes | Yes | Yes | No | 110 | True |
| D | Yes | Yes | Yes | Yes | 150 | True |
| E | No | Yes | Yes | No | 80 | True |

Scenario A's differential is that a transaction matching no rules is not flagged.

Scenario B's differential is that a transaction with a fraud score equal to the threshold is flagged.

Scenario C determines the evaluation of multiple matching rules, including nested logical conditions.

Scenario D determines that all four rules can match a single transaction and produce the maximum possible fraud score.

Scenario E determines that a transaction amount equal to the threshold in Rule 1 does not satisfy its strict greater-than condition.

### 5.3 Transaction Distribution

Transactions are generated by going through the five scenarios in a determined sequence.

| Batch Size | Transactions per Scenario | Expected Flagged | Expected Unflagged | Expected Rule Results |
|---:|---:|---:|---:|---:|
| 10 | 2 | 8 | 2 | 40 |
| 100 | 20 | 80 | 20 | 400 |
| 1,000 | 200 | 800 | 200 | 4,000 |

The deterministic distribution ensures that expected evaluation outcomes can be established before transactions are published to Kafka.

The resulting 80% flagging rate is intentional and is not intended to represent a realistic distribution of fraudulent transactions in a banking environment.

### 5.4 Transaction Identification

Each performance test run is assigned a unique UUID-based run identifier.

Each generated transaction has a unique transaction identifier consisting of:

- A PERF prefix identifying it as a performance testing transaction.
- The unique performance test run identifier.
- A sequential, six-digit transaction number.

Example transaction identifier:

`PERF-9b042d9361cd484d99080039d4ef81be-000265`

This naming convention allows for transactions belonging to a particular performance test run to be independently identified and reconciled without deleting historical transaction data or resetting the database between tests.

## 6. Execution Instructions

All commands should be executed from the project root with the Python virtual environment activated and the required application services running.

### 6.1 Generate and Publish Transactions

The transaction generator accepts a `--count` argument specifying the number of synthetic transactions to generate.

Execute a smoke test with 10 transactions:

```bash
python performance-tests/generate_transactions.py --count 10
```

Execute a performance test with 100 transactions:

```bash
python performance-tests/generate_transactions.py --count 100
```

Execute a performance test with 1,000 transactions:

```bash
python performance-tests/generate_transactions.py --count 1000
```

Each execution performs the following operations:

1. Generates a unique performance test run identifier.
2. Generates synthetic transactions and their expected evaluation outcomes.
3. Saves the initial expected results to a JSON file.
4. Publishes transactions to the Kafka transaction topic.
5. Records Kafka delivery acknowledgements.
6. Waits for transaction evaluations to be committed to PostgreSQL.
7. Calculates publishing and processing throughput.
8. Updates the JSON results file with the observed results.

### 6.2 Example Generator Output

The following output was obtained during the 1,000-transaction performance test:

```text
Performance test run: 9b042d9361cd484d99080039d4ef81be

Messages remaining in producer queue: 0
Transactions generated: 1000
Transactions acknowledged: 1000
Publishing duration: 0.583 seconds
Publishing throughput: 1714.36 transactions/second

Transactions completed: 1000
Processing duration: 6.323 seconds
Processing throughput: 158.16 transactions/second
Processing result: COMPLETED
```

The generator polls PostgreSQL to determine if all the expected transactions had completed the processing.

The polling timeout is 120 seconds, and it starts after the Kafka producer flushes and database connection has been established.

If processing does not complete within this polling period, the generator reports the number of outstanding transactions.

### 6.3 Reconcile Transaction Results

After generating transactions, execute the reconciliation script using the run identifier returned by the generator.

```bash
python performance-tests/reconcile_results.py --run-id <run-id>
```

For example:

```bash
python performance-tests/reconcile_results.py --run-id 9b042d9361cd484d99080039d4ef81be
```

The reconciliation script performs the following checks:

- Performance test run integrity.
- Kafka delivery acknowledgement completeness.
- Transaction and transaction evaluation completeness.
- Duplicate and unexpected transaction detection.
- Fraud score, flag and decision reason accuracy.
- Individual rule evaluation completeness.
- Rule match, applied weight and rule version accuracy.

If reconciliation is successful, the script will also retrieve the transaction timestamps and calculates latency statistics.

### 6.4 Example Reconciliation Output

The following reconciliation results were obtained during
the 1,000-transaction performance test:

```text
Run integrity discrepancies: 0
Expected transactions: 1000
Retrieved transactions: 1000
Transaction discrepancies: 0
Expected rule results: 4000
Retrieved rule results: 4000
Rule discrepancies: 0
Kafka discrepancies: 0

Total discrepancies: 0
Reconciliation result: PASSED

Latency measurements retrieved: 1000
```

If discrepancies are identified, the reconciliation script reports the discrepancies and terminates with a non-zero exit status.

### 6.5 Test Run Isolation

Each execution generates a new run identifier and a new set of transaction identifiers.

Multiple performance tests can be done without resetting the database or deleting any previous transaction evaluation results.

Performance testing transactions and their evaluation results remain stored in PostgreSQL after execution.

The scripts should therefore be executed against a dedicated development or testing environment, rather than a production banking environment.

## 7. Performance Metric Definitions

The performance testing framework measures both batch-level throughput and individual transaction latency.

### 7.1 Publishing Throughput

Publishing duration is measured from the start of transaction
publishing until the Kafka producer completes its flush operation.

Publishing throughput is calculated as:

```text
Publishing throughput = Acknowledged transactions / Publishing duration
```

The result is shown as transactions per second (TPS).

This metric measures the observed rate at which transactions are successfully published to and acknowledged by Kafka.
It doesn't measure the rate at which transactions are evaluated by the Fraud Rule Engine.

### 7.2 Committed Processing Throughput

Processing duration is measured from the start of transaction publishing until the database polling operation finishes.

Processing throughput is calculated as:

```text
Processing throughput = Completed transactions / Processing duration
```

The result is shown as transactions per second (TPS).

A transaction is considered completed when its evaluation status is COMPLETED and a corresponding transaction evaluation exists in PostgreSQL.

This measurement includes publishing overhead, Kafka delivery, consumer processing, database persistence and polling overhead.

It represents observed batch processing throughput rather than the isolated execution speed of the rule evaluator.

### 7.3 Transaction Timestamps

Three application timestamps are used to calculate individual transaction latency.

| Timestamp | Description |
|---|---|
| timestamp | Transaction event timestamp, assigned immediately before publishing during performance testing |
| received_at | Timestamp recorded when the Kafka listener receives the transaction |
| evaluated_at | Timestamp recorded after rule evaluation, fraud scoring and decision determination |

All timestamps are interpreted using UTC during reconciliation.

### 7.4 Ingestion Latency

Ingestion latency measures the time that passed between transaction event creation and receipt by the Kafka listener.

```text
Ingestion latency = received_at - timestamp
```

This measurement includes producer overhead, Kafka delivery, consumer scheduling and time spent waiting for consumption.

It should not be interpreted exclusively as Kafka network or broker latency.

### 7.5 Evaluation Latency

Evaluation latency measures the time that passed between the receipt
by the Kafka listener and determination of the fraud decision.

```text
Evaluation latency = evaluated_at - received_at
```

This measurement includes application processing performed before the fraud decision is determined, including transaction validation, database operations, rule retrieval, rule evaluation and fraud score calculation.

It does not exclusively measure rule execution time.

### 7.6 Decision Latency

Decision latency measures the time that passed between the transaction
event creation and determination of the fraud decision.

```text
Decision latency = evaluated_at - timestamp
```

Decision latency is equivalent to the sum of ingestion latency
and evaluation latency.

The evaluated_at timestamp is recorded before final evaluation result persistence and database transaction commit.

Decision latency does not represent the complete time required for evaluation results to become available to external systems.

### 7.7 Latency Statistics

All latency measurements are expressed in milliseconds.

The reconciliation script calculates the following statistics:

| Statistic | Description |
|---|---|
| Count | Number of latency measurements |
| Minimum | Lowest observed latency |
| Maximum | Highest observed latency |
| Mean | Arithmetic average latency |
| Median | Middle value of the ordered latency measurements |
| P95 | 95th percentile latency |
| P99 | 99th percentile latency |

Percentiles are calculated using the nearest-rank method.

Percentile measurements provide insight into the distribution of transaction latency and help identify performance behaviour that may not be apparent from average latency alone.

Maximum latency measurements are retained to ensure that unusually slow transactions remain visible in the reported performance results.

## 8. Observed Performance Results

Three performance tests were conducted on 26 November 2026 using batches of 10, 100 and 1,000 synthetic transactions.

The same rule configuration and deterministic transaction scenarios were used across all three test runs.

### 8.1 Transaction Processing and Reconciliation

| Metric | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Transactions generated | 10 | 100 | 1,000 |
| Transactions acknowledged | 10 | 100 | 1,000 |
| Transactions completed | 10 | 100 | 1,000 |
| Completion rate | 100% | 100% | 100% |
| Flagged transactions | 8 | 80 | 800 |
| Unflagged transactions | 2 | 20 | 200 |
| Expected rule results | 40 | 400 | 4,000 |
| Retrieved rule results | 40 | 400 | 4,000 |
| Run integrity discrepancies | 0 | 0 | 0 |
| Transaction discrepancies | 0 | 0 | 0 |
| Rule discrepancies | 0 | 0 | 0 |
| Kafka discrepancies | 0 | 0 | 0 |
| Reconciliation result | PASSED | PASSED | PASSED |

All three performance test runs completed successfully with no reconciliation discrepancies.

### 8.2 Throughput Results

| Metric | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Publishing duration (s) | 0.658 | 0.567 | 0.583 |
| Publishing throughput (TPS) | 15.19 | 176.43 | 1,714.36 |
| Processing duration (s) | 1.701 | 1.255 | 6.323 |
| Processing throughput (TPS) | 5.88 | 79.69 | 158.16 |

The highest observed committed processing throughput was 158.16 transactions per second during the 1,000-transaction test.

### 8.3 Ingestion Latency

All measurements are expressed in milliseconds.

| Statistic | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Count | 10 | 100 | 1,000 |
| Minimum | 956.35 | 603.38 | 638.64 |
| Maximum | 1,615.80 | 1,201.37 | 6,210.82 |
| Mean | 1,440.18 | 931.63 | 4,868.05 |
| Median | 1,476.07 | 929.47 | 5,273.80 |
| P95 | 1,615.80 | 1,185.98 | 6,120.49 |
| P99 | 1,615.80 | 1,198.25 | 6,194.35 |

### 8.4 Evaluation Latency

All measurements are expressed in milliseconds.

| Statistic | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Count | 10 | 100 | 1,000 |
| Minimum | 6.38 | 1.12 | 0.39 |
| Maximum | 309.54 | 38.50 | 1,191.41 |
| Mean | 39.24 | 2.69 | 2.73 |
| Median | 9.18 | 1.96 | 0.61 |
| P95 | 309.54 | 5.68 | 4.95 |
| P99 | 309.54 | 11.37 | 9.67 |

### 8.5 Decision Latency

All measurements are expressed in milliseconds.

| Statistic | 10 Transactions | 100 Transactions | 1,000 Transactions |
|---|---:|---:|---:|
| Count | 10 | 100 | 1,000 |
| Minimum | 1,265.89 | 641.88 | 756.50 |
| Maximum | 1,622.61 | 1,202.63 | 6,211.26 |
| Mean | 1,479.42 | 934.32 | 4,870.78 |
| Median | 1,486.07 | 931.03 | 5,274.75 |
| P95 | 1,622.61 | 1,187.41 | 6,121.04 |
| P99 | 1,622.61 | 1,199.55 | 6,194.89 |

### 8.6 Consolidated Results

Across the three reported performance test runs:

- 1,110 synthetic transactions were generated.
- 1,110 transactions were acknowledged by Kafka.
- 1,110 transactions were successfully evaluated and stored.
- 4,440 individual rule evaluation results were reconciled.
- No reconciliation discrepancies were identified.

The results showed successful transaction processing and evaluation accuracy under the different tested workloads.

These measurements show the observed performance within the local testing environment and shouldn't be interpreted as maximum sustainable throughput or production performance guarantees.

## 9. Kafka Consumer Lag and Dead-Letter Verification

Following completion of the 1,000-transaction performance test, additional Kafka verification was performed to assess consumer lag and inspect the dead-letter topics.

### 9.1 Consumer Lag Verification

The below command was executed to inspect the
fraud-engine-group consumer group:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server kafka:29092 \
  --describe \
  --group fraud-engine-group
```

The following results were noted:

| Topic | Partition | Current Offset | Log-End Offset | Lag |
|---|---:|---:|---:|---:|
| fraud-transactions | 0 | 379 | 379 | 0 |
| fraud-transactions | 1 | 369 | 369 | 0 |
| fraud-transactions | 2 | 393 | 393 | 0 |
| fraud-transactions.DLT | 0 | 0 | 0 | 0 |
| fraud-transactions.DLT | 1 | 0 | 0 | 0 |
| fraud-transactions.DLT | 2 | 0 | 0 | 0 |

Consumer lag represents the difference between the log-end offset and the consumer group's committed offset.

Zero consumer lag was observed across all transaction partitions, confirming that the consumer group had caught up with the published transaction workload.

All three transaction partitions were assigned to a single Kafka consumer during testing.

The reported offsets include transactions published before the three reported performance test runs.

### 9.2 Dead-Letter Topic Verification

The Fraud Rule Engine uses two dead-letter topics:

- `fraud-transactions.DLT`
- `fraud-transactions.DLT.INVALID`

The below command was executed to inspect the log-end offsets of both dead-letter topics:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-get-offsets.sh \
  --bootstrap-server kafka:29092 \
  --topic 'fraud-transactions\.DLT(\.INVALID)?' \
  --time latest
```

The following results were observed:

| Topic | Partition 0 | Partition 1 | Partition 2 |
|---|---:|---:|---:|
| fraud-transactions.DLT | 0 | 0 | 0 |
| fraud-transactions.DLT.INVALID | 0 | 0 | 0 |

All six dead-letter topic partitions had a log-end offset of zero.

This provides additional evidence that no transactions
were directed to either dead-letter topic during the performance tests.

### 9.3 Verification Summary

The post-test Kafka inspection noted the following:

- Zero outstanding consumer lag across all three transaction partitions.
- Zero log-end offsets across both dead-letter topics.
- Reasonably balanced transaction distribution across the three transaction partitions.

These observations complement the transaction and rule-level reconciliation performed against PostgreSQL.

Consumer lag alone does not establish successful or accurate transaction evaluation. Database reconciliation is therefore required to independently verify the stored evaluation outcomes.

The Kafka inspection was done after completion of the performance tests. Consumer lag was not continuously monitored during execution, and dead-letter topic offsets were not separately recorded before and after each test.

## 10. Performance Analysis

### 10.1 Throughput Behaviour

Committed processing throughput increased as the
transaction batch size increased.

| Batch Size | Processing Throughput (TPS) |
|---:|---:|
| 10 | 5.88 |
| 100 | 79.69 |
| 1,000 | 158.16 |

The increase in observed throughput suggests that fixed processing overheads have a proportionally greater impact on smaller transaction batches.

Runtime variability and application warm-up may also influence the observed results.

Publishing throughput exceeded committed processing throughput across all three test runs.

During the 1,000-transaction test, Kafka acknowledged all transactions within 0.583 seconds, while the complete batch was processed within 6.323 seconds.

This shows the advantage of asynchronous transaction processing, where the producing system can publish transactions without having to wait for individual fraud evaluation results.

### 10.2 Latency Behaviour

The following table compares mean latency measurements
across the three reported test runs.

| Batch Size | Ingestion (ms) | Evaluation (ms) | Decision (ms) |
|---:|---:|---:|---:|
| 10 | 1,440.18 | 39.24 | 1,479.42 |
| 100 | 931.63 | 2.69 | 934.32 |
| 1,000 | 4,868.05 | 2.73 | 4,870.78 |

During the 1,000-transaction test, ingestion latency accounted for approximately 99.94% of mean decision latency.

The increase in ingestion latency is consistent with transactions accumulating in Kafka while the consumer processes previously published transactions.

However, the measurements do not show Kafka itself as the performance bottleneck.

Consumer concurrency, database persistence, thread scheduling and other application processing overheads may influence the rate at which transactions are consumed.

### 10.3 Evaluation Latency

During the 1,000-transaction test, the following evaluation
latency measurements were observed:

| Statistic | Evaluation Latency (ms) |
|---|---:|
| Median | 0.61 |
| Mean | 2.73 |
| P95 | 4.95 |
| P99 | 9.67 |
| Maximum | 1,191.41 |

The median and percentile measurements show that most transactions reached a fraud decision shortly after being received by the Kafka listener.

These measurements include application processing before the fraud decision and should not be interpreted as isolated rule execution times.

### 10.4 Evaluation Latency Outlier

One transaction experienced an evaluation latency of 1,191.41 milliseconds during the 1,000-transaction test.

Transaction identifier:

`PERF-9b042d9361cd484d99080039d4ef81be-000265`

The transaction belonged to Scenario E and was accurately evaluated with a fraud score of 80.

Further investigation identified the following evaluation
latencies for transactions belonging to the same scenario:

| Transaction Suffix | Evaluation Latency (ms) |
|---|---:|
| 000265 | 1,191.41 |
| 000005 | 117.86 |
| 000520 | 10.10 |

These transactions had identical rule-relevant inputs and expected evaluation outcomes.

The difference in the noted latency suggests that rule condition complexity alone is not likely to explain the outlier.

Application logs were inspected around the relevant processing timestamps. No warnings or errors were identified in the inspected log window.

The available evidence was not enough to explain the root cause of the latency spike.

The transaction was successfully evaluated, persisted and reconciled without discrepancies.

The outlier has been retained in all reported performance statistics to accurately represent observed application behaviour.

### 10.5 Consumer Concurrency

The Kafka transaction topic was made up of three partitions.

During performance testing, all three partitions were assigned to a single transaction consumer.

### 10.6 Overall Assessment

The performance tests demonstrated successful processing of batches of up to 1,000 synthetic transactions using the configured four-rule workload.

All reported test runs completed with zero reconciliation discrepancies.

The highest observed committed processing throughput was 158.16 transactions per second.

The results provide a baseline against which future performance improvements can be measured.

They do not establish maximum sustainable processing capacity or compliance with a production performance service-level agreement.