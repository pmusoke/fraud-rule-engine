import json
import argparse
import os
import psycopg
import statistics
import math
from pathlib import Path
from psycopg.rows import dict_row

def load_run_results(run_id):
    results_directory = Path(__file__).resolve().parent / "results"

    file_path = results_directory / f"{run_id}.json"

    if not file_path.is_file():
        raise FileNotFoundError(
            f"Results file not found: {file_path}"
        )

    with file_path.open("r", encoding="utf-8") as file:
        run_results = json.load(file)

    return run_results


def create_database_connection():
    password = os.environ.get("DB_PASSWORD")

    if not password:
        raise ValueError(
            "DB_PASSWORD environment variable is not set"
        )

    return psycopg.connect(
        host="localhost",
        port=5433,
        dbname="frauddb",
        user="frauduser",
        password=password,
        row_factory=dict_row,
        connect_timeout=5,
        options="-c default_transaction_read_only=on"
    )

def fetch_transaction_evaluations(connection, run_id):
    with connection.cursor() as cursor:
        cursor.execute("""
            SELECT
                t.transaction_id,
                t.evaluation_status,
                te.id AS evaluation_id,
                te.fraud_score,
                te.flagged,
                te.decision_reason
            FROM transactions t
            LEFT JOIN transaction_evaluations te
                ON t.id = te.transaction_id
            WHERE t.transaction_id LIKE %s
            ORDER BY t.transaction_id
            """, (f"PERF-{run_id}-%",))

        return cursor.fetchall()

def fetch_rule_results(connection, transaction_ids):
    with connection.cursor() as cursor:
        cursor.execute("""
            SELECT
                t.transaction_id,
                err.rule_id,
                err.matched,
                err.weight_applied,
                err.rule_version_number
            FROM transactions t
            JOIN transaction_evaluations te
                ON t.id = te.transaction_id
            JOIN evaluation_rule_results err
                ON te.id = err.transaction_evaluation_id
            WHERE t.transaction_id = ANY(%s)
            ORDER BY t.transaction_id, err.rule_id
        """, (transaction_ids,))

        return cursor.fetchall()

def fetch_latency_measurements(connection, transaction_ids):
    with connection.cursor() as cursor:
        cursor.execute("""
            SELECT
                t.transaction_id,
                EXTRACT(EPOCH FROM (
                    t.received_at - t.timestamp
                )) * 1000 AS ingestion_ms,
                EXTRACT(EPOCH FROM (
                    (te.evaluated_at AT TIME ZONE 'UTC')
                    - t.received_at
                )) * 1000 AS evaluation_ms,
                EXTRACT(EPOCH FROM (
                    (te.evaluated_at AT TIME ZONE 'UTC')
                    - t.timestamp
                )) * 1000 AS decision_ms
            FROM transactions t
            JOIN transaction_evaluations te
                ON t.id = te.transaction_id
            WHERE t.transaction_id = ANY(%s)
            ORDER BY t.transaction_id
        """, (transaction_ids,))

        return cursor.fetchall()

def calculate_latency_statistics(values):
    sorted_values = sorted(values)

    count = len(sorted_values)

    if count == 0:
        raise ValueError("No latency measurements available")

    return {
        "count": count,
        "min": min(sorted_values),
        "max": max(sorted_values),
        "mean": statistics.mean(sorted_values),
        "median": statistics.median(sorted_values),
        "p95": sorted_values[math.ceil(count * 0.95) - 1],
        "p99": sorted_values[math.ceil(count * 0.99) - 1]
    }

def reconcile_transaction_evaluations(expected_results, actual_results):
    discrepancies = []

    expected_transaction_ids = {
        result["transactionId"]
        for result in expected_results
    }

    actual_results_by_id = {}

    for actual in actual_results:
        transaction_id = actual["transaction_id"]

        if transaction_id not in expected_transaction_ids:
            discrepancies.append(
                f"{transaction_id}: Unexpected transaction in database"
            )

        if transaction_id in actual_results_by_id:
            discrepancies.append(
                f"{transaction_id}: Duplicate transaction or evaluation"
            )

        actual_results_by_id[transaction_id] = actual

    for expected in expected_results:
        transaction_id = expected["transactionId"]

        actual = actual_results_by_id.get(transaction_id)

        if actual is None:
            discrepancies.append(
                f"{transaction_id}: Transaction missing from database"
            )
            continue

        if actual["evaluation_id"] is None:
            discrepancies.append(
                f"{transaction_id}: Evaluation missing"
            )
            continue

        if actual["evaluation_status"] != "COMPLETED":
            discrepancies.append(
                f"{transaction_id}: Evaluation status is not COMPLETED"
            )

        if actual["fraud_score"] != expected["expected_score"]:
            discrepancies.append(
                f"{transaction_id}: Incorrect fraud score"
            )

        if actual["flagged"] != expected["expected_flagged"]:
            discrepancies.append(
                f"{transaction_id}: Incorrect fraud flag"
            )

        expected_decision_reason = (
            "SCORE_THRESHOLD_EXCEEDED"
            if expected["expected_flagged"]
            else "BELOW_THRESHOLD"
        )

        if actual["decision_reason"] != expected_decision_reason:
            discrepancies.append(
                f"{transaction_id}: Incorrect decision reason"
            )

    return discrepancies

def reconcile_rule_results(expected_results, actual_rule_results):
    discrepancies = []

    rule_weights = {
        1: 30,
        2: 40,
        4: 40,
        5: 40
    }

    rule_versions = {
        1: 2,
        2: 1,
        4: 2,
        5: 2
    }

    actual_rules_by_transaction = {}

    for actual in actual_rule_results:
        transaction_id = actual["transaction_id"]
        rule_id = actual["rule_id"]

        if transaction_id not in actual_rules_by_transaction:
            actual_rules_by_transaction[transaction_id] = {}

        transaction_rules = actual_rules_by_transaction[transaction_id]

        if rule_id in transaction_rules:
            discrepancies.append(
                f"{transaction_id}: Duplicate result for rule {rule_id}"
            )

        transaction_rules[rule_id] = actual

    for expected in expected_results:
        transaction_id = expected["transactionId"]
        expected_matched_rules = expected["expected_matched_rule_ids"]

        actual_rules = actual_rules_by_transaction.get(
            transaction_id, {}
        )

        for rule_id in actual_rules:
            if rule_id not in rule_weights:
                discrepancies.append(
                    f"{transaction_id}: Unexpected rule {rule_id}"
                )

        for rule_id, weight in rule_weights.items():
            actual = actual_rules.get(rule_id)

            if actual is None:
                discrepancies.append(
                    f"{transaction_id}: Missing result for rule {rule_id}"
                )
                continue

            expected_matched = rule_id in expected_matched_rules
            expected_weight = weight if expected_matched else 0

            if actual["matched"] != expected_matched:
                discrepancies.append(
                    f"{transaction_id}: Incorrect match for rule {rule_id}"
                )

            if actual["weight_applied"] != expected_weight:
                discrepancies.append(
                    f"{transaction_id}: Incorrect weight for rule {rule_id}"
                )

            if actual["rule_version_number"] != rule_versions[rule_id]:
                discrepancies.append(
                    f"{transaction_id}: Incorrect version for rule {rule_id}"
                )

    return discrepancies

def reconcile_kafka_delivery(run_results):
    discrepancies = []

    expected_results = run_results["expected_results"]
    delivery_results = run_results["delivery_results"]

    expected_transaction_ids = {
        result["transactionId"]
        for result in expected_results
    }

    for transaction_id in expected_transaction_ids:
        delivery = delivery_results.get(transaction_id)

        if delivery is None:
            discrepancies.append(
                f"{transaction_id}: Missing Kafka delivery report"
            )
            continue

        if delivery["acknowledged"] is not True:
            discrepancies.append(
                f"{transaction_id}: Kafka delivery not acknowledged"
            )

    for transaction_id in delivery_results:
        if transaction_id not in expected_transaction_ids:
            discrepancies.append(
                f"{transaction_id}: Unexpected Kafka delivery report"
            )

    if run_results["remaining_messages"] != 0:
        discrepancies.append(
            "Producer queue was not successfully drained"
        )

    return discrepancies


def reconcile_run_integrity(run_results, run_id):
    discrepancies = []

    expected_results = run_results["expected_results"]

    transaction_ids = [
        result["transactionId"]
        for result in expected_results
    ]

    if run_results["run_id"] != run_id:
        discrepancies.append(
            "Run ID does not match the results file"
        )

    if run_results["transaction_count"] != len(expected_results):
        discrepancies.append(
            "Transaction count does not match expected results"
        )

    if not expected_results:
        discrepancies.append(
            "No expected transactions found"
        )

    if len(transaction_ids) != len(set(transaction_ids)):
        discrepancies.append(
            "Duplicate transaction IDs in expected results"
        )

    for transaction_id in transaction_ids:
        if not transaction_id.startswith(f"PERF-{run_id}-"):
            discrepancies.append(
                f"{transaction_id}: Incorrect run ID prefix"
            )

    return discrepancies

if __name__ == "__main__":
    parser = argparse.ArgumentParser(
        description="Reconcile fraud engine performance test results"
    )

    parser.add_argument(
        "--run-id",
        required=True,
        help="Performance test run ID"
    )

    args = parser.parse_args()

    run_id = args.run_id

    run_results = load_run_results(run_id)

    integrity_discrepancies = reconcile_run_integrity(
        run_results,
        run_id
    )

    print(f"Run integrity discrepancies: {len(integrity_discrepancies)}")

    for discrepancy in integrity_discrepancies:
        print(discrepancy)

    if integrity_discrepancies:
        print("Reconciliation result: FAILED")
        raise SystemExit(1)

    expected_results = run_results["expected_results"]

    transaction_ids = [
        result["transactionId"]
        for result in expected_results
    ]

    with create_database_connection() as connection:
        actual_results = fetch_transaction_evaluations(
            connection,
            run_id
        )

        print(f"Expected transactions: {len(transaction_ids)}")
        print(f"Retrieved transactions: {len(actual_results)}")

        actual_rule_results = fetch_rule_results(
            connection,
            transaction_ids
        )

        transaction_discrepancies = reconcile_transaction_evaluations(
            expected_results,
            actual_results
        )

        print(
            f"Transaction discrepancies: {len(transaction_discrepancies)}"
        )

        for discrepancy in transaction_discrepancies:
            print(discrepancy)

        print(f"Expected rule results: {len(transaction_ids) * 4}")
        print(f"Retrieved rule results: {len(actual_rule_results)}")

        rule_discrepancies = reconcile_rule_results(
            expected_results,
            actual_rule_results
        )

        print(f"Rule discrepancies: {len(rule_discrepancies)}")

        for discrepancy in rule_discrepancies:
            print(discrepancy)

        kafka_discrepancies = reconcile_kafka_delivery(run_results)

        print(f"Kafka discrepancies: {len(kafka_discrepancies)}")

        for discrepancy in kafka_discrepancies:
            print(discrepancy)


        total_discrepancies = (
            len(transaction_discrepancies)
            + len(rule_discrepancies)
            + len(kafka_discrepancies)
        )

        print(f"\nTotal discrepancies: {total_discrepancies}")

        if total_discrepancies == 0:
            print("Reconciliation result: PASSED")
        else:
            print("Reconciliation result: FAILED")
            raise SystemExit(1)

        latency_measurements = fetch_latency_measurements(
            connection,
            transaction_ids
        )

        print(f"\nLatency measurements retrieved: {len(latency_measurements)}")

        for latency_type in ["ingestion_ms", "evaluation_ms", "decision_ms"]:
            values = [
                measurement[latency_type]
                for measurement in latency_measurements
            ]

            latency_statistics = calculate_latency_statistics(values)

            print(f"\n{latency_type}:")
            print(f"  Count:   {latency_statistics['count']}")
            print(f"  Minimum: {latency_statistics['min']:.2f} ms")
            print(f"  Maximum: {latency_statistics['max']:.2f} ms")
            print(f"  Mean:    {latency_statistics['mean']:.2f} ms")
            print(f"  Median:  {latency_statistics['median']:.2f} ms")
            print(f"  P95:     {latency_statistics['p95']:.2f} ms")
            print(f"  P99:     {latency_statistics['p99']:.2f} ms")
