package com.fraudengine.fraudruleengine.record;

import com.fraudengine.fraudruleengine.enums.*;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionEvaluationInput(
        String customerId,
        BigDecimal amount,
        Currency currency,
        TransactionType transactionType,
        Instant timestamp,
        String deviceId,
        DeviceType deviceType,
        String location,
        Country country,
        String ipAddress,
        String merchantId,
        Category category
) {
}
