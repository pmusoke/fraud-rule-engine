package com.fraudengine.fraudruleengine.ruleengine;

import com.fraudengine.fraudruleengine.record.TransactionEvaluationInput;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

public class TransactionFieldRetrieverTest {

    private final TransactionFieldRetriever retriever = new TransactionFieldRetriever();

    @Test
    void shouldRetrieveDeviceId() {

        // Arrange
        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("15000.00"),
                null, // currency
                null, // transactionType
                Instant.parse("2026-11-23T10:00:00Z"),
                "DEVICE-123",
                null, // deviceType
                "Pretoria",
                null, // country
                "192.168.1.100",
                "MERCHANT-001",
                null  // category
        );

        // Act
        Object result = retriever.retrieve(transaction, "deviceId");

        // Assert
        assertEquals("DEVICE-123", result);
    }

    @Test
    void shouldRetrieveLocation() {

        // Arrange
        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("15000.00"),
                null,
                null,
                Instant.parse("2026-11-23T10:00:00Z"),
                "DEVICE-123",
                null,
                "Pretoria",
                null,
                "192.168.1.100",
                "MERCHANT-001",
                null
        );

        // Act
        Object result = retriever.retrieve(transaction, "location");

        // Assert
        assertEquals("Pretoria", result);
    }

    @Test
    void shouldRetrieveIpAddress() {

        // Arrange
        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("15000.00"),
                null,
                null,
                Instant.parse("2026-11-23T10:00:00Z"),
                "DEVICE-123",
                null,
                "Pretoria",
                null,
                "192.168.1.100",
                "MERCHANT-001",
                null
        );

        // Act
        Object result = retriever.retrieve(transaction, "ipAddress");

        // Assert
        assertEquals("192.168.1.100", result);
    }

    @Test
    void shouldRetrieveMerchantId() {

        // Arrange
        TransactionEvaluationInput transaction = new TransactionEvaluationInput(
                "CUSTOMER-001",
                new BigDecimal("15000.00"),
                null,
                null,
                Instant.parse("2026-11-23T10:00:00Z"),
                "DEVICE-123",
                null,
                "Pretoria",
                null,
                "192.168.1.100",
                "MERCHANT-001",
                null
        );

        // Act
        Object result = retriever.retrieve(transaction, "merchantId");

        // Assert
        assertEquals("MERCHANT-001", result);
    }
}
