#!/bin/sh
set -eu

BOOTSTRAP_SERVER="${KAFKA_BOOTSTRAP_SERVER:-localhost:9092}"
KAFKA_TOPICS="/opt/kafka/bin/kafka-topics.sh"

echo "Waiting for Kafka..."

until "$KAFKA_TOPICS" \
  --bootstrap-server "$BOOTSTRAP_SERVER" \
  --list >/dev/null 2>&1; do
    sleep 2
done

echo "Kafka is ready."

for topic in \
  fraud-transactions \
  fraud-transactions.DLT \
  fraud-transactions.DLT.INVALID
do
  echo "Ensuring topic exists: $topic"

  "$KAFKA_TOPICS" \
    --bootstrap-server "$BOOTSTRAP_SERVER" \
    --create \
    --if-not-exists \
    --topic "$topic" \
    --partitions 3 \
    --replication-factor 1
done

echo "Kafka topic initialization complete."