package com.rmata.gateway.model;

import java.time.Instant;

public record OutboxEvent(
        String eventId,
        String aggregateId,
        String routingKey,
        String payloadJson,
        OutboxStatus status,
        int attempts,
        Instant createdAt
) {
    public enum OutboxStatus {
        PENDING,
        PUBLISHED,
        DEAD_LETTERED
    }

    public OutboxEvent withStatusAndAttempts(OutboxStatus newStatus, int newAttempts) {
        return new OutboxEvent(eventId, aggregateId, routingKey, payloadJson, newStatus, newAttempts, createdAt);
    }
}
