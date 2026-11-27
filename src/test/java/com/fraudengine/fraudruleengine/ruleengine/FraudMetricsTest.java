package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.metrics.FraudMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class FraudMetricsTest {

    private SimpleMeterRegistry meterRegistry;
    private FraudMetrics fraudMetrics;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        fraudMetrics = new FraudMetrics(meterRegistry);
    }

    @AfterEach
    void tearDown() {
        meterRegistry.close();
    }

    @Test
    void shouldInitialiseAllMetricsToZero() {
        // Arrange
        // Metrics are initialised in setUp().

        // Act
        double evaluated = meterRegistry
                .get("fraud.transactions.evaluated").counter().count();

        double flagged = meterRegistry
                .get("fraud.transactions.flagged").counter().count();

        double unflagged = meterRegistry
                .get("fraud.transactions.unflagged").counter().count();

        double duplicates = meterRegistry
                .get("fraud.transactions.duplicates").counter().count();

        double dltRecords = meterRegistry
                .get("fraud.dlt.records.received").counter().count();

        long evaluationCount = meterRegistry
                .get("fraud.evaluation.duration").timer().count();

        // Assert
        assertEquals(0.0, evaluated);
        assertEquals(0.0, flagged);
        assertEquals(0.0, unflagged);
        assertEquals(0.0, duplicates);
        assertEquals(0.0, dltRecords);
        assertEquals(0L, evaluationCount);
    }

    @Test
    void shouldRecordSuccessfulFlaggedEvaluation() {
        // Arrange
        long durationNanos = TimeUnit.MILLISECONDS.toNanos(10);

        // Act
        fraudMetrics.recordSuccessfulEvaluation(true, durationNanos);

        // Assert
        assertEquals(1.0, meterRegistry
                .get("fraud.transactions.evaluated").counter().count());

        assertEquals(1.0, meterRegistry
                .get("fraud.transactions.flagged").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.transactions.unflagged").counter().count());

        assertEquals(1L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldRecordSuccessfulUnflaggedEvaluation() {
        // Arrange
        long durationNanos = TimeUnit.MILLISECONDS.toNanos(5);

        // Act
        fraudMetrics.recordSuccessfulEvaluation(false, durationNanos);

        // Assert
        assertEquals(1.0, meterRegistry
                .get("fraud.transactions.evaluated").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.transactions.flagged").counter().count());

        assertEquals(1.0, meterRegistry
                .get("fraud.transactions.unflagged").counter().count());

        assertEquals(1L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldAccumulateMultipleSuccessfulEvaluations() {
        // Arrange
        long firstDuration = TimeUnit.MILLISECONDS.toNanos(10);
        long secondDuration = TimeUnit.MILLISECONDS.toNanos(20);
        long thirdDuration = TimeUnit.MILLISECONDS.toNanos(30);

        // Act
        fraudMetrics.recordSuccessfulEvaluation(true, firstDuration);
        fraudMetrics.recordSuccessfulEvaluation(false, secondDuration);
        fraudMetrics.recordSuccessfulEvaluation(true, thirdDuration);

        // Assert
        assertEquals(3.0, meterRegistry
                .get("fraud.transactions.evaluated").counter().count());

        assertEquals(2.0, meterRegistry
                .get("fraud.transactions.flagged").counter().count());

        assertEquals(1.0, meterRegistry
                .get("fraud.transactions.unflagged").counter().count());

        assertEquals(3L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());

        assertEquals(60.0, meterRegistry
                .get("fraud.evaluation.duration").timer()
                .totalTime(TimeUnit.MILLISECONDS), 0.000001);
    }

    @Test
    void shouldIncrementDuplicateTransactionCounter() {
        // Arrange
        double initialCount = meterRegistry
                .get("fraud.transactions.duplicates").counter().count();

        // Act
        fraudMetrics.recordDuplicateTransaction();
        fraudMetrics.recordDuplicateTransaction();

        // Assert
        assertEquals(initialCount + 2.0, meterRegistry
                .get("fraud.transactions.duplicates").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.transactions.evaluated").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.dlt.records.received").counter().count());

        assertEquals(0L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldIncrementDltRecordsReceivedCounter() {
        // Arrange
        double initialCount = meterRegistry
                .get("fraud.dlt.records.received").counter().count();

        // Act
        fraudMetrics.recordDltRecordReceived();
        fraudMetrics.recordDltRecordReceived();

        // Assert
        assertEquals(initialCount + 2.0, meterRegistry
                .get("fraud.dlt.records.received").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.transactions.evaluated").counter().count());

        assertEquals(0.0, meterRegistry
                .get("fraud.transactions.duplicates").counter().count());

        assertEquals(0L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());
    }

    @Test
    void shouldRecordCorrectEvaluationDuration() {
        // Arrange
        long durationNanos = TimeUnit.MILLISECONDS.toNanos(25);

        // Act
        fraudMetrics.recordSuccessfulEvaluation(true, durationNanos);

        // Assert
        assertEquals(1L, meterRegistry
                .get("fraud.evaluation.duration").timer().count());

        assertEquals(25.0, meterRegistry
                .get("fraud.evaluation.duration").timer()
                .totalTime(TimeUnit.MILLISECONDS), 0.000001);

        assertEquals(25.0, meterRegistry
                .get("fraud.evaluation.duration").timer()
                .mean(TimeUnit.MILLISECONDS), 0.000001);
    }
}
