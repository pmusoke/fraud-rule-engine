import json
import uuid
import argparse
import time
from datetime import datetime, timezone
from confluent_kafka import Producer
from pathlib import Path
from reconcile_results import create_database_connection

SCENARIOS = [
    {
        "name": "A",
        "amount": 5000,
        "country": "ZA",
        "currency": "ZAR",
        "expected_score": 0,
        "expected_flagged": False,
        "expected_matched_rule_ids": []
    },
    {
        "name": "B",
        "amount": 35000,
        "country": "ZA",
        "currency": "ZAR",
        "expected_score": 70,
        "expected_flagged": True,
        "expected_matched_rule_ids": [1, 4]
    },
    {
        "name": "C",
        "amount": 35000,
        "country": "UG",
        "currency": "USD",
        "expected_score": 110,
        "expected_flagged": True,
        "expected_matched_rule_ids": [1, 2, 4]
    },
    {
        "name": "D",
        "amount": 60000,
        "country": "UG",
        "currency": "USD",
        "expected_score": 150,
        "expected_flagged": True,
        "expected_matched_rule_ids": [1, 2, 4, 5]
    },
    {
        "name": "E",
        "amount": 30000,
        "country": "UG",
        "currency": "USD",
        "expected_score": 80,
        "expected_flagged": True,
        "expected_matched_rule_ids": [2, 4]
    }
]

def generate_transaction(run_id, sequence_number, scenario):
    transaction_id = f"PERF-{run_id}-{sequence_number:06d}"

    transaction = {
        "transactionId": transaction_id,
        "customerId": f"CUST-PERF-{sequence_number:06d}",
        "amount": scenario["amount"],
        "currency": scenario["currency"],
        "transactionType": "TRANSFER",
        "timestamp": datetime.now(timezone.utc).isoformat(),
        "country": scenario["country"],
        "deviceType": "MOBILE"
    }

    expected_result = {
        "transactionId": transaction_id,
        "scenario": scenario["name"],
        "expected_score": scenario["expected_score"],
        "expected_flagged": scenario["expected_flagged"],
        "expected_matched_rule_ids": scenario["expected_matched_rule_ids"]
    }

    return transaction, expected_result

def create_producer():
    producer_config = {
        "bootstrap.servers": "localhost:9092",
        "acks": "all",
        "enable.idempotence": True,
        "delivery.timeout.ms": 30000
    }

    return Producer(producer_config)

def delivery_report(error, message, delivery_results):
    transaction_id = message.key().decode("utf-8")

    if error is not None:
        delivery_results[transaction_id] = {
            "acknowledged": False,
            "error": str(error)
        }
    else:
        delivery_results[transaction_id] = {
            "acknowledged": True,
            "partition": message.partition(),
            "offset": message.offset()
        }


def save_run_results(
        run_id,
        expected_results,
        delivery_results,
        remaining_messages,
        publishing_duration,
        publishing_throughput,
        completed_count=None,
        processing_duration=None,
        processing_throughput=None
):

    results_directory = Path(__file__).resolve().parent / "results"

    results_directory.mkdir(parents=True, exist_ok=True)

    run_results = {
        "run_id": run_id,
        "transaction_count": len(expected_results),
        "remaining_messages": remaining_messages,
        "publishing_duration_seconds": publishing_duration,
        "publishing_throughput_tps": publishing_throughput,
        "completed_count": completed_count,
        "processing_duration_seconds": processing_duration,
        "processing_throughput_tps": processing_throughput,
        "expected_results": expected_results,
        "delivery_results": delivery_results
    }

    file_path = results_directory / f"{run_id}.json"
    temporary_file_path = results_directory / f"{run_id}.tmp"

    with temporary_file_path.open("w", encoding="utf-8") as file:
        json.dump(run_results, file, indent=2)

    temporary_file_path.replace(file_path)

    return file_path

def count_completed_evaluations(connection, transaction_ids):
    with connection.cursor() as cursor:
        cursor.execute("""
            SELECT COUNT(DISTINCT t.transaction_id) AS completed_count
            FROM transactions t
            JOIN transaction_evaluations te
                ON t.id = te.transaction_id
            WHERE t.transaction_id = ANY(%s)
                AND t.evaluation_status = 'COMPLETED'
        """, (transaction_ids,))

        return cursor.fetchone()["completed_count"]

def wait_for_completed_evaluations(
        connection,
        transaction_ids,
        timeout_seconds=120,
        polling_interval=0.1
):
    expected_count = len(transaction_ids)

    deadline = time.perf_counter() + timeout_seconds

    while True:
        completed_count = count_completed_evaluations(
            connection,
            transaction_ids
        )

        if completed_count == expected_count:
            return completed_count

        if time.perf_counter() >= deadline:
            return completed_count

        time.sleep(polling_interval)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(
        description="Generate synthetic fraud engine transactions"
    )

    parser.add_argument(
        "--count",
        type=int,
        default=5,
        help="Number of transactions to generate"
    )

    args = parser.parse_args()

    if args.count <= 0:
        parser.error("--count must be greater than zero")

    run_id = uuid.uuid4().hex
    producer = create_producer()

    delivery_results = {}
    expected_results = []
    transactions = []

    print(f"Performance test run: {run_id}")

    # Generate transactions and expected results
    for sequence_number in range(1, args.count + 1):
        scenario = SCENARIOS[(sequence_number - 1) % len(SCENARIOS)]

        transaction, expected_result = generate_transaction(
            run_id,
            sequence_number,
            scenario
        )

        transactions.append(transaction)
        expected_results.append(expected_result)

    # Save expected results before publishing
    file_path = save_run_results(
        run_id,
        expected_results,
        delivery_results,
        None,
        None,
        None
    )

    # Publish transactions
    publishing_start = time.perf_counter()

    for transaction in transactions:
        transaction["timestamp"] = datetime.now(timezone.utc).isoformat()

        producer.produce(
            topic="fraud-transactions",
            key=transaction["transactionId"],
            value=json.dumps(transaction),
            callback=lambda error, message: delivery_report(
                error, message, delivery_results
            )
        )

        producer.poll(0)

    remaining_messages = producer.flush(35)

    publishing_end = time.perf_counter()

    publishing_duration = publishing_end - publishing_start

    acknowledged_count = sum(
        1 for result in delivery_results.values()
        if result["acknowledged"]
    )

    publishing_throughput = acknowledged_count / publishing_duration

    transaction_ids = [
        result["transactionId"]
        for result in expected_results
    ]

    with create_database_connection() as connection:
        completed_count = wait_for_completed_evaluations(
            connection,
            transaction_ids
        )

    processing_end = time.perf_counter()

    processing_duration = processing_end - publishing_start

    processing_throughput = completed_count / processing_duration

    file_path = save_run_results(
        run_id,
        expected_results,
        delivery_results,
        remaining_messages,
        publishing_duration,
        publishing_throughput,
        completed_count,
        processing_duration,
        processing_throughput
    )

    print(f"Results saved to: {file_path}")

    print(f"Messages remaining in producer queue: {remaining_messages}")

    print(f"Transactions generated: {len(expected_results)}")
    print(f"Transactions acknowledged: {acknowledged_count}")
    print(f"Publishing duration: {publishing_duration:.3f} seconds")
    print(f"Publishing throughput: {publishing_throughput:.2f} transactions/second")

    print(f"\nTransactions completed: {completed_count}")
    print(f"Processing duration: {processing_duration:.3f} seconds")
    print(f"Processing throughput: {processing_throughput:.2f} transactions/second")

    if completed_count == len(expected_results):
        print("Processing result: COMPLETED")
    else:
        print("Processing result: TIMED OUT")
        print(f"Outstanding transactions: {len(expected_results) - completed_count}")