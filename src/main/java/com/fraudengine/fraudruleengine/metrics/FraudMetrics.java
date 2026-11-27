package com.fraudengine.fraudruleengine.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
public class FraudMetrics {

    private final Counter evaluatedTransactionsCounter;
    private final Counter flaggedTransactionsCounter;
    private final Counter unflaggedTransactionsCounter;
    private final Counter duplicateTransactionsCounter;
    private final Counter dltRecordsReceivedCounter;
    private final Timer evaluationDurationTimer;

    public FraudMetrics(MeterRegistry meterRegistry) {

        this.evaluatedTransactionsCounter = Counter
                .builder("fraud.transactions.evaluated")
                .description("Number of successfully committed transaction evaluations")
                .register(meterRegistry);

        this.flaggedTransactionsCounter = Counter
                .builder("fraud.transactions.flagged")
                .description("Number of successfully committed flagged transactions")
                .register(meterRegistry);

        this.unflaggedTransactionsCounter = Counter
                .builder("fraud.transactions.unflagged")
                .description("Number of successfully committed unflagged transactions")
                .register(meterRegistry);

        this.duplicateTransactionsCounter = Counter
                .builder("fraud.transactions.duplicates")
                .description("Number of identical duplicate transactions detected")
                .register(meterRegistry);

        this.dltRecordsReceivedCounter = Counter
                .builder("fraud.dlt.records.received")
                .description("Number of DLT record deliveries received")
                .register(meterRegistry);

        this.evaluationDurationTimer = Timer
                .builder("fraud.evaluation.duration")
                .description("Duration of successfully committed transaction evaluations")
                .publishPercentileHistogram()
                .register(meterRegistry);
    }

    public void recordSuccessfulEvaluation(boolean flagged, long durationNanos) {

        evaluatedTransactionsCounter.increment();

        if (flagged) {
            flaggedTransactionsCounter.increment();
        } else {
            unflaggedTransactionsCounter.increment();
        }

        evaluationDurationTimer.record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordDuplicateTransaction() {
        duplicateTransactionsCounter.increment();
    }

    public void recordDltRecordReceived() {
        dltRecordsReceivedCounter.increment();
    }
}