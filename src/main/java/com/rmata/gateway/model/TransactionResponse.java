package com.rmata.gateway.model;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionResponse(
        String transactionId,
        String externalReference,
        String sourceAccount,
        BigDecimal amount,
        String currency,
        String status,
        String deliveryState,
        Instant createdAt
) {}
